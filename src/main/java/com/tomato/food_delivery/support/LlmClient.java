package com.tomato.food_delivery.support;

import com.fasterxml.jackson.databind.*;
import com.tomato.food_delivery.config.AppProperties;
import com.tomato.food_delivery.entity.CustomerOrder;
import java.time.Duration;
import java.util.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Anthropic Messages API with tool use. */
@Component
public class LlmClient {
    public record Reply(String text, List<String> toolsUsed) {}

    private static final String SYSTEM = """
            You are Tomato's order support agent. Answer only from tool results about this one order.
            Always call tools before answering. Never guess a status, location, time or reason.
            If the data does not show a reason, say it cannot be determined. Reply in at most three sentences.""";

    private final AppProperties.Ai config;
    private final SupportTools tools;
    private final ObjectMapper json;
    private final RestClient http;

    public LlmClient(AppProperties props, SupportTools tools, ObjectMapper json) {
        this.config = props.ai();
        this.tools = tools;
        this.json = json;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    public boolean enabled() { return !config.apiKey().isBlank(); }

    public Reply ask(String question, CustomerOrder order) {
        List<Object> messages = new ArrayList<>();
        messages.add(Map.of("role", "user", "content", question));
        List<Map<String, Object>> definitions = SupportTools.CATALOGUE.entrySet().stream()
                .map(e -> Map.<String, Object>of("name", e.getKey(), "description", e.getValue(),
                        "input_schema", Map.of("type", "object", "properties", Map.of())))
                .toList();
        List<String> used = new ArrayList<>();
        for (int turn = 0; turn < 5; turn++) {
            JsonNode res = http.post().uri(config.url())
                    .header("x-api-key", config.apiKey()).header("anthropic-version", "2023-06-01")
                    .header("content-type", "application/json")
                    .body(Map.of("model", config.model(), "max_tokens", 500, "system", SYSTEM,
                            "tools", definitions, "messages", messages))
                    .retrieve().body(JsonNode.class);
            List<Object> results = new ArrayList<>();
            StringBuilder text = new StringBuilder();
            for (JsonNode block : res.path("content")) {
                if (block.path("type").asText().equals("tool_use")) {
                    String name = block.path("name").asText();
                    used.add(name);
                    results.add(Map.of("type", "tool_result", "tool_use_id", block.path("id").asText(),
                            "content", toJson(tools.run(name, order))));
                } else if (block.path("type").asText().equals("text")) {
                    text.append(block.path("text").asText());
                }
            }
            if (results.isEmpty()) return new Reply(text.toString().trim(), used);
            messages.add(Map.of("role", "assistant", "content", res.path("content")));
            messages.add(Map.of("role", "user", "content", results));
        }
        throw new IllegalStateException("Model did not finish");
    }

    private String toJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
