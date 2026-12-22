package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {
    @Id public String id;
    public String email;
    public String passwordHash;
    public String name;
    @Enumerated(EnumType.STRING) public Role role;
}
