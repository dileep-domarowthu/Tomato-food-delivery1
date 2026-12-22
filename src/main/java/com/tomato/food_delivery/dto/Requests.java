package com.tomato.food_delivery.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.tomato.food_delivery.enums.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public final class Requests {
    private Requests() {}

    public record Register(@NotBlank @Email String email, @NotBlank @Size(min = 8, max = 72) String password,
                           @NotBlank @Size(max = 120) String name, @NotNull Role role,
                           @DecimalMin("-85") @DecimalMax("85") Double latitude,
                           @DecimalMin("-180") @DecimalMax("180") Double longitude,
                           @Min(1) @Max(10) Integer capacity) {}
    public record Login(@NotBlank String email, @NotBlank String password) {}
    public record MenuItemCreate(@NotBlank String name, @NotNull @DecimalMin("1") BigDecimal price) {}
    public record Item(@JsonAlias("menuItemId") @NotBlank String menuItemId, @Min(1) @Max(50) int quantity) {}
    public record CreateOrder(@JsonAlias("restaurantId") @NotBlank String restaurantId,
                              List<@Valid @NotNull Item> items,
                              @DecimalMin("-85") @DecimalMax("85") Double latitude,
                              @DecimalMin("-180") @DecimalMax("180") Double longitude) {}
    public record Status(@NotNull OrderStatus status) {}
    /** Bounds match what Redis GEO accepts. */
    public record Location(@JsonAlias("lat") @NotNull @DecimalMin("-85") @DecimalMax("85") Double latitude,
                           @JsonAlias({"lng", "lon"}) @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}
    public record Point(@NotNull @DecimalMin("-85") @DecimalMax("85") Double lat,
                        @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng) {}
    public record EvalActors(@Min(0) @Max(1000) int riders, @Min(0) @Max(500) int restaurants,
                             @Min(0) @Max(2000) int customers, @NotNull @Valid Point near,
                             @Min(1) @Max(10) Integer riderCapacity) {}
    public record Ask(String orderId, @NotBlank @Size(max = 500) String question) {}
}
