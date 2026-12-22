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
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService payments;

    public PaymentController(PaymentService payments) { this.payments = payments; }

    /** byte[] keeps the exact bytes that were signed. */
    @PostMapping("/webhook")
    public Map<String, String> webhook(@RequestHeader(value = "X-Signature", required = false) String signature,
                                       @RequestBody byte[] body) {
        return payments.handle(signature, body);
    }
}
