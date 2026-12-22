package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "order_status_history")
public class OrderStatusHistory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String orderId;
    @Enumerated(EnumType.STRING) public OrderStatus status;
    public String actorId;
    public Instant createdAt = Instant.now();
}
