package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "orders")
public class CustomerOrder {
    @Id public String id;
    public String customerId;
    public String restaurantId;
    public String riderId;
    @Enumerated(EnumType.STRING) public OrderStatus status;
    public BigDecimal total;
    public double restaurantLat;
    public double restaurantLng;
    public double dropLat;
    public double dropLng;
    public Instant paidAt;
    public Instant acceptedAt;
    public Instant readyAt;
    public Instant assignedAt;
    public Instant pickedUpAt;
    public Instant deliveredAt;
    public Instant nextDispatchAt;
    @Column(updatable = false) public Instant createdAt = Instant.now();
    public Instant updatedAt = Instant.now();

    @PreUpdate
    void touch() { updatedAt = Instant.now(); }
}
