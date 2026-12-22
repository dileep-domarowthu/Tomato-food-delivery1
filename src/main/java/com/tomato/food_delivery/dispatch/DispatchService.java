package com.tomato.food_delivery.dispatch;

import com.tomato.food_delivery.config.AppProperties;
import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import com.tomato.food_delivery.repository.*;
import com.tomato.food_delivery.service.*;
import com.tomato.food_delivery.util.Geo;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DispatchService {
    private final OrderRepository orders;
    private final RiderOfferRepository offers;
    private final RiderProfileRepository riders;
    private final RiderLocationService locations;
    private final IdGenerator ids;
    private final AppProperties.Dispatch config;

    public DispatchService(OrderRepository orders, RiderOfferRepository offers, RiderProfileRepository riders,
                           RiderLocationService locations, IdGenerator ids, AppProperties props) {
        this.orders = orders;
        this.offers = offers;
        this.riders = riders;
        this.locations = locations;
        this.ids = ids;
        this.config = props.dispatch();
    }

    /** Offers one READY order to the best eligible rider. Safe to call any number of times. */
    @Transactional
    public Optional<String> dispatch(String orderId) {
        CustomerOrder order = orders.lock(orderId).orElse(null);
        if (order == null || order.status != OrderStatus.READY || order.riderId != null
                || offers.existsByOrderIdAndStatus(orderId, OfferStatus.PENDING)) {
            return Optional.empty();
        }
        double radius = config.radiusKm();
        if (config.surgeEnabled() && order.readyAt.isBefore(Instant.now().minusSeconds(60))) {
            radius *= 1.5;
        }
        for (var candidate : rank(order, locations.nearest(order.restaurantLat, order.restaurantLng, radius))) {
            if (offers.existsByOrderIdAndRiderId(orderId, candidate.riderId())) continue;
            RiderProfile rider = riders.lockIfFree(candidate.riderId()).orElse(null);
            if (rider == null) continue;
            // Open offers hold a slot, so capacity is reserved while the rider decides.
            int held = rider.activeOrders + offers.findOpen(rider.userId, Instant.now()).size();
            if (held >= rider.capacity) continue;
            RiderOffer offer = new RiderOffer();
            offer.id = ids.next("OFFER");
            offer.orderId = orderId;
            offer.riderId = rider.userId;
            offer.status = OfferStatus.PENDING;
            offer.expiresAt = Instant.now().plusSeconds(config.offerSeconds());
            offers.save(offer);
            return Optional.of(offer.id);
        }
        order.nextDispatchAt = Instant.now().plusSeconds(3);
        return Optional.empty();
    }

    /** Batching bonus: a rider already heading to the same restaurant for a nearby drop counts as 1 km closer. */
    private List<RiderLocationService.Candidate> rank(CustomerOrder order, List<RiderLocationService.Candidate> nearest) {
        if (!config.batchingEnabled()) return nearest;
        Map<String, Double> score = new HashMap<>();
        for (var c : nearest) {
            boolean sameRoute = orders.findByRiderIdAndStatusIn(c.riderId(), List.of(OrderStatus.READY)).stream()
                    .anyMatch(o -> o.restaurantId.equals(order.restaurantId)
                            && Geo.km(o.dropLat, o.dropLng, order.dropLat, order.dropLng) <= 1.5);
            score.put(c.riderId(), c.km() - (sameRoute ? 1.0 : 0));
        }
        return nearest.stream().sorted(Comparator.comparingDouble(c -> score.get(c.riderId()))).toList();
    }
}
