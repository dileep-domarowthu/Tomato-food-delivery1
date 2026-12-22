package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "restaurant_menu_items")
public class MenuItem {
    @Id public String id;
    public String restaurantId;
    public String name;
    public BigDecimal price;
    public boolean available = true;
}
