package com.tomato.food_delivery.exception;

import java.time.Instant;
import java.util.List;

/** The one error shape used by every endpoint. */
public record ApiError(Detail error, Instant timestamp) {
    public record Detail(String code, String message, List<String> details) {}

    public static ApiError of(String code, String message, List<String> details) {
        return new ApiError(new Detail(code, message, details), Instant.now());
    }
    public static ApiError of(String code, String message) {
        return of(code, message, List.of());
    }
}
