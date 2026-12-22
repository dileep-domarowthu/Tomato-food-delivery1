package com.tomato.food_delivery;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import com.tomato.food_delivery.util.Hmac;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.*;
import org.testcontainers.containers.*;

/** Real PostgreSQL and Redis. Needs Docker. Each test uses its own city area so riders do not mix. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.eval-enabled=true", "app.dispatch.offer-seconds=4", "app.rate-limit-enabled=false", "app.ai.api-key="})
class DispatchIntegrationTest {
    static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:16-alpine");
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    static { PG.start(); REDIS.start(); }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", PG::getJdbcUrl);
        r.add("spring.datasource.username", PG::getUsername);
        r.add("spring.datasource.password", PG::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired StringRedisTemplate redis;
    final HttpClient http = HttpClient.newHttpClient();

    record Res(int code, JsonNode body) {}

    HttpRequest.Builder req(String path, String token) {
        var b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Content-Type", "application/json");
        if (token != null) b.header("Authorization", "Bearer " + token);
        return b;
    }

    Res call(HttpRequest request) throws Exception {
        var r = http.send(request, HttpResponse.BodyHandlers.ofString());
        return new Res(r.statusCode(), json.readTree(r.body().isBlank() ? "{}" : r.body()));
    }

    Res post(String path, String token, String body, String... headers) throws Exception {
        var b = req(path, token).POST(HttpRequest.BodyPublishers.ofString(body));
        if (headers.length > 0) b.headers(headers);
        return call(b.build());
    }

    Res get(String path, String token) throws Exception { return call(req(path, token).GET().build()); }

    JsonNode actors(int riders, double lat) throws Exception {
        return post("/api/eval/actors", null, """
                {"riders":%d,"restaurants":1,"customers":2,"near":{"lat":%s,"lng":77.6},"rider_capacity":2}"""
                .formatted(riders, lat)).body();
    }

    static String id(JsonNode a, String kind, int i) { return a.get(kind).get(i).get("id").asText(); }
    static String token(JsonNode a, String kind, int i) { return a.get(kind).get(i).get("token").asText(); }

    Res order(JsonNode a, String key) throws Exception {
        return post("/api/orders", token(a, "customers", 0),
                "{\"restaurant_id\":\"" + id(a, "restaurants", 0) + "\"}", "Idempotency-Key", key);
    }

    Res pay(Res order, String eventId, String secret) throws Exception {
        String body = "{\"id\":\"%s\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"%s\",\"amount\":%s}}"
                .formatted(eventId, order.body().get("id").asText(), order.body().get("total").asText());
        long t = Instant.now().getEpochSecond();
        return post("/api/payments/webhook", null, body, "X-Signature", "t=" + t + ",v1=" + Hmac.sign(secret, t, body.getBytes()));
    }

    Res status(String orderId, String token, String status) throws Exception {
        return post("/api/orders/" + orderId + "/status", token, "{\"status\":\"" + status + "\"}");
    }

    String readyOrder(JsonNode a) throws Exception {
        Res o = order(a, UUID.randomUUID().toString());
        String orderId = o.body().get("id").asText();
        assertEquals(200, pay(o, UUID.randomUUID().toString(), "whsec_aiopen_r2_test").code());
        assertEquals(200, status(orderId, token(a, "restaurants", 0), "ACCEPTED").code());
        assertEquals(200, status(orderId, token(a, "restaurants", 0), "READY").code());
        return orderId;
    }

    JsonNode offers(JsonNode a, int rider) throws Exception {
        return get("/api/riders/" + id(a, "riders", rider) + "/offers", token(a, "riders", rider)).body().get("offers");
    }

    Res accept(JsonNode a, int rider, String offerId) throws Exception {
        return post("/api/riders/" + id(a, "riders", rider) + "/offers/" + offerId + "/accept", token(a, "riders", rider), "");
    }

    @Test
    void idempotencyPaymentAndStateRules() throws Exception {
        JsonNode a = actors(0, 10.0);
        Res first = order(a, "key-1");
        assertEquals(201, first.code());
        assertEquals(first.body().get("id"), order(a, "key-1").body().get("id"));
        assertEquals(422, post("/api/orders", token(a, "customers", 0), "{\"restaurant_id\":\"REST0\"}",
                "Idempotency-Key", "key-1").code());
        String orderId = first.body().get("id").asText();
        assertEquals(409, status(orderId, token(a, "restaurants", 0), "ACCEPTED").code());
        assertEquals(401, pay(first, "evt-a", "wrong-secret").code());
        assertEquals(200, pay(first, "evt-a", "whsec_aiopen_r2_test").code());
        assertEquals(409, pay(first, "evt-a", "whsec_aiopen_r2_test").code());
        assertEquals("PLACED", get("/api/orders/" + orderId, token(a, "customers", 0)).body().get("status").asText());
        assertEquals(403, get("/api/orders/" + orderId, token(a, "customers", 1)).code());
        assertEquals(403, get("/api/orders/" + orderId + "/track", token(a, "customers", 1)).code());
        assertEquals(401, get("/api/orders/" + orderId, "not-a-jwt").code());
        assertEquals(403, post("/api/orders", token(a, "restaurants", 0), "{\"restaurant_id\":\"r\"}",
                "Idempotency-Key", "y").code());
        var support = post("/api/support/ask", token(a, "customers", 0),
                "{\"order_id\":\"" + orderId + "\",\"question\":\"where is my order?\"}");
        assertEquals("PLACED", support.body().get("status").asText());
    }

    @Test
    void parallelAcceptsGiveOneAssignment() throws Exception {
        JsonNode a = actors(2, 11.0);
        String orderId = readyOrder(a);
        Thread.sleep(1500);
        int rider = offers(a, 0).size() == 1 ? 0 : 1;
        String offerId = offers(a, rider).get(0).get("offer_id").asText();
        try (var pool = Executors.newFixedThreadPool(8)) {
            List<Callable<Integer>> calls = Collections.nCopies(8, () -> accept(a, rider, offerId).code());
            for (var f : pool.invokeAll(calls)) assertEquals(200, f.get());   // retries are idempotent
        }
        assertEquals(404, accept(a, 1 - rider, offerId).code());
        assertEquals(id(a, "riders", rider), get("/api/orders/" + orderId, token(a, "customers", 0)).body().get("rider_id").asText());
    }

    @Test
    void capacityIsNeverExceeded() throws Exception {
        JsonNode a = actors(1, 12.0);
        for (int i = 0; i < 4; i++) readyOrder(a);
        Thread.sleep(2000);
        assertEquals(2, offers(a, 0).size());
        for (JsonNode f : offers(a, 0)) assertEquals(200, accept(a, 0, f.get("offer_id").asText()).code());
        Thread.sleep(2000);
        assertEquals(0, offers(a, 0).size());
    }

    @Test
    void lateAcceptIsRejected() throws Exception {
        JsonNode a = actors(1, 13.0);
        readyOrder(a);
        Thread.sleep(1500);
        String offerId = offers(a, 0).get(0).get("offer_id").asText();
        Thread.sleep(4000);
        assertEquals(409, accept(a, 0, offerId).code());
    }

    @Test
    void silentRiderGetsNoOffer() throws Exception {
        JsonNode a = actors(1, 14.0);
        redis.opsForZSet().add("riders:seen", id(a, "riders", 0), System.currentTimeMillis() - 61_000);
        readyOrder(a);
        Thread.sleep(2000);
        assertEquals(0, offers(a, 0).size());
    }

    @Test
    void trackingStreamsLocation() throws Exception {
        JsonNode a = actors(1, 15.0);
        String orderId = readyOrder(a);
        Thread.sleep(1500);
        assertEquals(200, accept(a, 0, offers(a, 0).get(0).get("offer_id").asText()).code());
        var stream = http.send(req("/api/orders/" + orderId + "/track", token(a, "customers", 0)).GET().build(),
                HttpResponse.BodyHandlers.ofInputStream()).body();
        var lines = new BufferedReader(new InputStreamReader(stream));
        var found = CompletableFuture.supplyAsync(() -> lines.lines().anyMatch(l -> l.startsWith("event:location")));
        Thread.sleep(300);
        post("/api/riders/" + id(a, "riders", 0) + "/location", token(a, "riders", 0), "{\"latitude\":15.001,\"longitude\":77.6}");
        assertTrue(found.get(5, TimeUnit.SECONDS));
        stream.close();
    }
}
