package com.tomato.food_delivery.tracking;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import com.tomato.food_delivery.entity.CustomerOrder;
import com.tomato.food_delivery.enums.OrderStatus;
import com.tomato.food_delivery.repository.OrderRepository;
import com.tomato.food_delivery.service.*;
import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** SSE gateway. Events travel over Redis pub/sub so any instance can serve any subscriber. */
@Service
public class TrackingService {
    public static final String CHANNEL = "tracking";

    private final Map<String, Set<SseEmitter>> subscribers = new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final OrderRepository orders;
    private final EtaService eta;
    private final RiderLocationService locations;

    public TrackingService(StringRedisTemplate redis, ObjectMapper json, OrderRepository orders, EtaService eta,
                           RiderLocationService locations) {
        this.redis = redis;
        this.json = json;
        this.orders = orders;
        this.eta = eta;
        this.locations = locations;
    }

    /** The caller has already checked ownership. A reconnect simply gets a fresh snapshot. */
    public SseEmitter subscribe(String orderId) {
        SseEmitter emitter = new SseEmitter(Duration.ofMinutes(30).toMillis());
        subscribers.computeIfAbsent(orderId, k -> ConcurrentHashMap.newKeySet()).add(emitter);
        Runnable remove = () -> remove(orderId, emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        synchronized (emitter) {
            CustomerOrder o = orders.findById(orderId).orElseThrow();
            send(orderId, emitter, "snapshot", write(data(o)));
        }
        return emitter;
    }

    private Map<String, Object> data(CustomerOrder o) {
        var p = locations.position(o.riderId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orderId", o.id);
        m.put("status", o.status.name());
        m.put("riderId", o.riderId);
        if (p != null) {
            m.put("latitude", p.getY());
            m.put("longitude", p.getX());
        }
        m.put("etaMinutes", eta.minutes(o, p == null ? null : p.getY(), p == null ? null : p.getX()));
        return m;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onOrderChanged(OrderChanged event) {
        CustomerOrder o = orders.findById(event.orderId()).orElseThrow();
        // Cache what a GPS ping needs, so pings never read PostgreSQL.
        String key = "order:" + o.id + ":track";
        Map<String, String> hash = new HashMap<>();
        hash.put("status", o.status.name());
        hash.put("restLat", String.valueOf(o.restaurantLat));
        hash.put("restLng", String.valueOf(o.restaurantLng));
        hash.put("dropLat", String.valueOf(o.dropLat));
        hash.put("dropLng", String.valueOf(o.dropLng));
        if (o.acceptedAt != null) hash.put("acceptedAt", o.acceptedAt.toString());
        redis.opsForHash().putAll(key, hash);
        redis.expire(key, Duration.ofDays(1));
        if (o.riderId != null) {
            if (o.status.isTerminal()) redis.opsForSet().remove(riderKey(o.riderId), o.id);
            else redis.opsForSet().add(riderKey(o.riderId), o.id);
        }
        publish(o.id, "status", data(o));
    }

    public void onLocation(String riderId, double lat, double lng) {
        Set<String> orderIds = redis.opsForSet().members(riderKey(riderId));
        if (orderIds == null) return;
        for (String orderId : orderIds) {
            Map<Object, Object> h = redis.opsForHash().entries("order:" + orderId + ":track");
            if (h.isEmpty()) continue;
            OrderStatus status = OrderStatus.valueOf((String) h.get("status"));
            String accepted = (String) h.get("acceptedAt");
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderId", orderId);
            m.put("latitude", lat);
            m.put("longitude", lng);
            m.put("etaMinutes", eta.minutes(status, num(h, "restLat"), num(h, "restLng"), num(h, "dropLat"),
                    num(h, "dropLng"), lat, lng, accepted == null ? null : Instant.parse(accepted)));
            publish(orderId, "location", m);
        }
    }

    /** Called for every pub/sub message, on every instance. */
    public void deliver(String message) {
        try {
            JsonNode node = json.readTree(message);
            String orderId = node.get("orderId").asText();
            for (SseEmitter emitter : subscribers.getOrDefault(orderId, Set.of())) {
                send(orderId, emitter, node.get("event").asText(), node.get("data").toString());
            }
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    @Scheduled(fixedDelay = 15000)
    public void heartbeat() {
        subscribers.forEach((orderId, set) -> set.forEach(e -> send(orderId, e, "ping", "{}")));
    }

    private void publish(String orderId, String event, Map<String, Object> data) {
        redis.convertAndSend(CHANNEL, write(Map.of("orderId", orderId, "event", event, "data", data)));
    }

    private void send(String orderId, SseEmitter emitter, String event, String data) {
        synchronized (emitter) {
            try {
                emitter.send(SseEmitter.event().name(event).data(data, MediaType.TEXT_PLAIN));
            } catch (IOException | IllegalStateException e) {
                remove(orderId, emitter);
            }
        }
    }

    private void remove(String orderId, SseEmitter emitter) {
        subscribers.computeIfPresent(orderId, (k, set) -> {
            set.remove(emitter);
            return set.isEmpty() ? null : set;
        });
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String riderKey(String riderId) { return "rider:" + riderId + ":orders"; }
    private static double num(Map<Object, Object> h, String key) { return Double.parseDouble((String) h.get(key)); }
}
