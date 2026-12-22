package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rider_profiles")
public class RiderProfile {
    @Id public String userId;
    public int capacity;
    public int activeOrders;
}
