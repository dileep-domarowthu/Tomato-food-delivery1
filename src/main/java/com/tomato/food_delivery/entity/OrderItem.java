package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "order_items")
public class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String orderId;
    public String menuItemId;
    public int quantity;
    public BigDecimal unitPrice;
}
