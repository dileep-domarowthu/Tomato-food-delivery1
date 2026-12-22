package com.tomato.food_delivery.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class Responses {
    private Responses() {}

    public record Auth(String id, Role role, String token) {}
    public record Order(String id, OrderStatus status, BigDecimal total, String customerId, String restaurantId,
                        String riderId, Integer etaMinutes, Instant createdAt) {
        public static Order of(CustomerOrder o, Integer eta) {
            return new Order(o.id, o.status, o.total, o.customerId, o.restaurantId, o.riderId, eta, o.createdAt);
        }
    }
    public record Menu(String id, String name, BigDecimal price) {
        public static Menu of(MenuItem m) { return new Menu(m.id, m.name, m.price); }
    }
    public record Offer(String offerId, String orderId) {}
    public record Offers(List<Offer> offers) {}
    public record Accepted(String offerId, String orderId, String status) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Actor(String id, String token, Integer capacity) {}
    public record Actors(List<Actor> riders, List<Actor> restaurants, List<Actor> customers) {}
    public record Support(String orderId, OrderStatus status, String answer, boolean late, DelayReason delayReason,
                          List<String> toolsUsed, String source) {}
}
