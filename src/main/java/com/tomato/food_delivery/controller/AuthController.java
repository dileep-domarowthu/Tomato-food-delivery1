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
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) { this.auth = auth; }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Responses.Auth register(@Valid @RequestBody Requests.Register request) { return auth.register(request); }

    @PostMapping("/login")
    public Responses.Auth login(@Valid @RequestBody Requests.Login request) { return auth.login(request); }

    @GetMapping("/me")
    public CurrentUser me(@AuthenticationPrincipal CurrentUser user) { return user; }
}
