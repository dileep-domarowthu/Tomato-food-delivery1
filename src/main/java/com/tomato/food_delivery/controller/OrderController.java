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
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orders;
    private final TrackingService tracking;

    public OrderController(OrderService orders, TrackingService tracking) {
        this.orders = orders;
        this.tracking = tracking;
    }

    @PostMapping
    public ResponseEntity<Responses.Order> create(@AuthenticationPrincipal CurrentUser user,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody Requests.CreateOrder request) {
        if (user.role() != Role.CUSTOMER) throw ApiException.forbidden();
        return ResponseEntity.status(HttpStatus.CREATED).body(orders.create(user, key, request));
    }

    @PostMapping("/{id}/status")
    public Responses.Order status(@AuthenticationPrincipal CurrentUser user, @PathVariable String id,
                                  @Valid @RequestBody Requests.Status request) {
        return orders.changeStatus(user, id, request.status());
    }

    @GetMapping
    public List<Responses.Order> list(@AuthenticationPrincipal CurrentUser user) { return orders.mine(user); }

    @GetMapping("/{id}")
    public Responses.Order get(@AuthenticationPrincipal CurrentUser user, @PathVariable String id) {
        return orders.view(orders.findVisible(user, id));
    }

    @GetMapping(value = "/{id}/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter track(@AuthenticationPrincipal CurrentUser user, @PathVariable String id) {
        if (user.role() != Role.CUSTOMER && user.role() != Role.ADMIN) throw ApiException.forbidden();
        orders.findVisible(user, id);
        return tracking.subscribe(id);
    }
}
