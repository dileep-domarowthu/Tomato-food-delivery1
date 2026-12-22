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
@RequestMapping("/api/eval")
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "app.eval-enabled", havingValue = "true")
public class EvaluationController {
    private final AccountService accounts;
    private final JwtService jwt;
    private final RiderLocationService locations;
    private final MenuItemRepository menu;
    private final IdGenerator ids;
    private final String passwordHash;

    public EvaluationController(AccountService accounts, JwtService jwt, RiderLocationService locations,
            MenuItemRepository menu, IdGenerator ids, org.springframework.security.crypto.password.PasswordEncoder encoder) {
        this.accounts = accounts;
        this.jwt = jwt;
        this.locations = locations;
        this.menu = menu;
        this.ids = ids;
        // One random password for all test actors: they authenticate by token.
        this.passwordHash = encoder.encode(UUID.randomUUID().toString());
    }

    @PostMapping("/actors")
    public Responses.Actors actors(@Valid @RequestBody Requests.EvalActors req) {
        int capacity = req.riderCapacity() == null ? 2 : req.riderCapacity();
        List<Responses.Actor> riders = new ArrayList<>(), restaurants = new ArrayList<>(), customers = new ArrayList<>();
        for (int i = 0; i < req.riders(); i++) {
            User u = create(Role.RIDER, req, capacity);
            locations.update(u.id, jitter(req.near().lat()), jitter(req.near().lng()));
            riders.add(new Responses.Actor(u.id, jwt.issue(u.id, u.role), capacity));
        }
        for (int i = 0; i < req.restaurants(); i++) {
            User u = create(Role.RESTAURANT, req, capacity);
            MenuItem m = new MenuItem();
            m.id = ids.next("ITEM");
            m.restaurantId = u.id;
            m.name = "Test meal";
            m.price = java.math.BigDecimal.valueOf(450);
            menu.save(m);
            restaurants.add(new Responses.Actor(u.id, jwt.issue(u.id, u.role), null));
        }
        for (int i = 0; i < req.customers(); i++) {
            User u = create(Role.CUSTOMER, req, capacity);
            customers.add(new Responses.Actor(u.id, jwt.issue(u.id, u.role), null));
        }
        return new Responses.Actors(riders, restaurants, customers);
    }

    private User create(Role role, Requests.EvalActors req, int capacity) {
        return accounts.create(role, null, passwordHash, null, jitter(req.near().lat()), jitter(req.near().lng()), capacity);
    }

    private static double jitter(double v) {
        return v + (Math.random() - 0.5) * 0.02;
    }
}
