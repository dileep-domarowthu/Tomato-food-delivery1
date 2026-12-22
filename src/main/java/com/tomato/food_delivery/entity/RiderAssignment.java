package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rider_assignments")
public class RiderAssignment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String orderId;
    public String riderId;
    public boolean active = true;
}
