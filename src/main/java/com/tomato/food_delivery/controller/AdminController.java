package com.tomato.food_delivery.controller;

import com.tomato.food_delivery.config.*;
import com.tomato.food_delivery.dispatch.*;
import com.tomato.food_delivery.dto.*;
import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import com.tomato.food_delivery.exception.*;
import com.tomato.food_delivery.payment.*;
import com.tomato.food_delivery.repository.*;
import com.tomato.food_delivery.security.*;
import com.tomato.food_delivery.service.*;
import com.tomato.food_delivery.support.*;
import com.tomato.food_delivery.tracking.*;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final OrderRepository orders;
    private final UserRepository users;
    private final RiderLocationService locations;
    private final DelayClassificationService delays;

    public AdminController(OrderRepository orders, UserRepository users, RiderLocationService locations,
                           DelayClassificationService delays) {
        this.orders = orders;
        this.users = users;
        this.locations = locations;
        this.delays = delays;
    }

    private void requireAdmin(CurrentUser user) {
        if (user.role() != Role.ADMIN) throw ApiException.forbidden();
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(@AuthenticationPrincipal CurrentUser user) {
        requireAdmin(user);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (OrderStatus s : OrderStatus.values()) byStatus.put(s.name(), orders.countByStatus(s));
        Map<String, Long> byRole = new LinkedHashMap<>();
        for (Role r : Role.values()) byRole.put(r.name(), users.countByRole(r));
        return Map.of("orders", byStatus, "users", byRole, "online_riders", locations.onlineCount());
    }

    /** Delay reasons for ops, over the latest 200 orders. */
    @GetMapping("/delays")
    public List<Map<String, Object>> delays(@AuthenticationPrincipal CurrentUser user) {
        requireAdmin(user);
        List<Map<String, Object>> out = new ArrayList<>();
        for (CustomerOrder o : orders.findTop200ByOrderByCreatedAtDesc()) {
            var d = delays.classify(o);
            if (d.late()) out.add(Map.of("order_id", o.id, "status", o.status, "reason", d.reason(),
                    "minutes_over", d.minutesOver()));
        }
        return out;
    }
}
