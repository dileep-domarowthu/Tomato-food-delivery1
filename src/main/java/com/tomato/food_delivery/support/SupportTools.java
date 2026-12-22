package com.tomato.food_delivery.support;

import com.tomato.food_delivery.entity.CustomerOrder;
import com.tomato.food_delivery.repository.*;
import com.tomato.food_delivery.service.*;
import java.util.*;
import org.springframework.stereotype.Component;

/**
 * Read-only tools bound to ONE order whose ownership was already checked.
 * The model cannot pass an order id, so it cannot read anyone else's data.
 */
@Component
public class SupportTools {
    public static final Map<String, String> CATALOGUE = Map.of(
            "getOrderDetails", "Order total, restaurant and creation time",
            "getOrderStatus", "Current order status",
            "getAssignedRider", "Rider assigned to the order, if any",
            "getRiderLocation", "Latest live rider position, if online",
            "calculateETA", "Estimated minutes until delivery",
            "getOrderStatusHistory", "Timestamped status changes",
            "getDelayReason", "Whether the order is late and why");

    private final OrderStatusHistoryRepository history;
    private final UserRepository users;
    private final RiderLocationService locations;
    private final OrderService orders;
    private final DelayClassificationService delays;

    public SupportTools(OrderStatusHistoryRepository history, UserRepository users, RiderLocationService locations,
                        OrderService orders, DelayClassificationService delays) {
        this.history = history;
        this.users = users;
        this.locations = locations;
        this.orders = orders;
        this.delays = delays;
    }

    public Object run(String tool, CustomerOrder o) {
        return switch (tool) {
            case "getOrderDetails" -> Map.of("orderId", o.id, "total", o.total, "createdAt", o.createdAt.toString(),
                    "restaurant", users.findById(o.restaurantId).map(u -> u.name).orElse("unknown"));
            case "getOrderStatus" -> Map.of("status", o.status.name());
            case "getAssignedRider" -> o.riderId == null ? Map.of("assigned", false)
                    : Map.of("assigned", true, "name", users.findById(o.riderId).map(u -> u.name).orElse("unknown"));
            case "getRiderLocation" -> {
                var p = locations.position(o.riderId);
                yield p == null ? Map.of("available", false)
                        : Map.of("available", true, "latitude", p.getY(), "longitude", p.getX());
            }
            case "calculateETA" -> {
                Integer minutes = orders.view(o).etaMinutes();
                yield minutes == null ? Map.of("available", false) : Map.of("available", true, "etaMinutes", minutes);
            }
            case "getOrderStatusHistory" -> history.findByOrderIdOrderById(o.id).stream()
                    .map(h -> Map.of("status", h.status.name(), "at", h.createdAt.toString())).toList();
            case "getDelayReason" -> {
                var d = delays.classify(o);
                yield Map.of("late", d.late(), "reason", d.reason().name(), "minutesOverBudget", d.minutesOver());
            }
            default -> Map.of("error", "unknown tool");
        };
    }
}
