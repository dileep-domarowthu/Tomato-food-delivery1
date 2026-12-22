package com.tomato.food_delivery.entity;

import com.tomato.food_delivery.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rider_offers")
public class RiderOffer {
    @Id public String id;
    public String orderId;
    public String riderId;
    @Enumerated(EnumType.STRING) public OfferStatus status;
    public Instant expiresAt;
}
