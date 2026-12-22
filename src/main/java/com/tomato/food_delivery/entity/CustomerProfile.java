package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "customer_profiles")
public class CustomerProfile {
    @Id public String userId;
}
