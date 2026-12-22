package com.tomato.food_delivery;

import static com.tomato.food_delivery.enums.OrderStatus.*;
import static org.junit.jupiter.api.Assertions.*;

import com.tomato.food_delivery.util.Hmac;
import org.junit.jupiter.api.Test;

class UnitTest {
    @Test
    void onlyLegalTransitions() {
        assertTrue(PLACED.canTransitionTo(ACCEPTED));
        assertTrue(PICKED_UP.canTransitionTo(DELIVERED));
        assertFalse(DELIVERED.canTransitionTo(ACCEPTED));
        assertFalse(CANCELLED.canTransitionTo(PLACED));
        assertFalse(PICKED_UP.canTransitionTo(CANCELLED));
        assertFalse(PENDING_PAYMENT.canTransitionTo(ACCEPTED));
    }

    @Test
    void signatureVerification() {
        byte[] body = "{\"id\":\"evt_1\"}".getBytes();
        String header = "t=1000,v1=" + Hmac.sign("secret", 1000, body);
        assertTrue(Hmac.verify("secret", header, body, 1000, 300));
        assertFalse(Hmac.verify("other", header, body, 1000, 300));
        assertFalse(Hmac.verify("secret", header, "{}".getBytes(), 1000, 300));
        assertFalse(Hmac.verify("secret", header, body, 2000, 300));
        assertFalse(Hmac.verify("secret", "garbage", body, 1000, 300));
    }
}
