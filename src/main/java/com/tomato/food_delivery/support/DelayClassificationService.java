package com.tomato.food_delivery.support;

import com.tomato.food_delivery.entity.CustomerOrder;
import com.tomato.food_delivery.enums.*;
import com.tomato.food_delivery.service.EtaService;
import com.tomato.food_delivery.util.Geo;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;

/** Rule based, from real timestamps. The stage that overran its budget the most wins. */
@Service
public class DelayClassificationService {
    public record Delay(boolean late, DelayReason reason, long minutesOver) {}

    private final EtaService eta;

    public DelayClassificationService(EtaService eta) { this.eta = eta; }

    public Delay classify(CustomerOrder o) {
        if (o.status == OrderStatus.CANCELLED) return new Delay(false, DelayReason.UNKNOWN, 0);
        Instant now = o.deliveredAt != null ? o.deliveredAt : Instant.now();
        Map<DelayReason, Long> over = new EnumMap<>(DelayReason.class);
        add(over, DelayReason.PAYMENT_DELAY, o.createdAt, o.paidAt, now, 5);
        add(over, DelayReason.RESTAURANT_DELAY, o.paidAt, o.acceptedAt, now, 5);
        add(over, DelayReason.RESTAURANT_DELAY, o.acceptedAt, o.readyAt, now, 20);
        add(over, DelayReason.DISPATCH_DELAY, o.readyAt, o.assignedAt, now, 3);
        Instant waitingFrom = o.assignedAt != null && o.readyAt != null && o.readyAt.isAfter(o.assignedAt)
                ? o.readyAt : o.assignedAt;
        add(over, DelayReason.RIDER_DELAY, waitingFrom, o.pickedUpAt, now, 10);
        long drive = (long) eta.travelMinutes(Geo.km(o.restaurantLat, o.restaurantLng, o.dropLat, o.dropLng));
        add(over, DelayReason.RIDER_DELAY, o.pickedUpAt, o.deliveredAt, now, drive + 10);
        return over.entrySet().stream().max(Map.Entry.comparingByValue())
                .map(e -> new Delay(true, e.getKey(), e.getValue()))
                .orElse(new Delay(false, DelayReason.UNKNOWN, 0));
    }

    private void add(Map<DelayReason, Long> over, DelayReason reason, Instant from, Instant to, Instant now, long budget) {
        if (from == null) return;
        long excess = Duration.between(from, to != null ? to : now).toMinutes() - budget;
        if (excess > 0) over.merge(reason, excess, Long::sum);
    }
}
