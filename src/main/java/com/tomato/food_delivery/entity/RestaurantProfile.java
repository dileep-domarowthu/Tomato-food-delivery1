package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "restaurant_profiles")
public class RestaurantProfile {
    @Id public String userId;
    public double latitude;
    public double longitude;
}
