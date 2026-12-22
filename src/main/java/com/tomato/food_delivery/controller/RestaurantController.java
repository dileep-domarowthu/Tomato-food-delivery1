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
@RequestMapping("/api/restaurants")
public class RestaurantController {
    private final MenuItemRepository menu;
    private final IdGenerator ids;

    public RestaurantController(MenuItemRepository menu, IdGenerator ids) {
        this.menu = menu;
        this.ids = ids;
    }

    @PostMapping("/me/menu")
    @ResponseStatus(HttpStatus.CREATED)
    public Responses.Menu add(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody Requests.MenuItemCreate body) {
        if (user.role() != Role.RESTAURANT) throw ApiException.forbidden();
        MenuItem m = new MenuItem();
        m.id = ids.next("ITEM");
        m.restaurantId = user.id();
        m.name = body.name();
        m.price = body.price();
        return Responses.Menu.of(menu.save(m));
    }

    @GetMapping("/{id}/menu")
    public List<Responses.Menu> list(@PathVariable String id) {
        return menu.findByRestaurantId(id).stream().map(Responses.Menu::of).toList();
    }
}
