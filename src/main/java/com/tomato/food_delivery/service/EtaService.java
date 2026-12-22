package com.tomato.food_delivery.service;

import com.tomato.food_delivery.config.AppProperties;
import com.tomato.food_delivery.entity.CustomerOrder;
import com.tomato.food_delivery.enums.OrderStatus;
import com.tomato.food_delivery.util.Geo;
import java.time.*;
import org.springframework.stereotype.Service;

@Service
public class EtaService {
    private final AppProperties.Eta config;

    public EtaService(AppProperties props) { config = props.eta(); }

    public double travelMinutes(double km) {
        return km * config.roadFactor() / config.speedKmph() * 60;
    }

    /**
     * Minutes until delivery. Rider position may be null. Before pickup the rider must reach the restaurant
     * while the kitchen finishes, so we take the slower of the two, then add the drive to the customer.
     */
    public Integer minutes(OrderStatus status, double restLat, double restLng, double dropLat, double dropLng,
                           Double riderLat, Double riderLng, Instant acceptedAt) {
        if (status.isTerminal() || status == OrderStatus.PENDING_PAYMENT) return null;
        if (status == OrderStatus.PICKED_UP) {
            double fromLat = riderLat != null ? riderLat : restLat;
            double fromLng = riderLng != null ? riderLng : restLng;
            return (int) Math.ceil(travelMinutes(Geo.km(fromLat, fromLng, dropLat, dropLng)));
        }
        double prepLeft = 0;
        if (status != OrderStatus.READY) {
            double spent = acceptedAt == null ? 0 : Duration.between(acceptedAt, Instant.now()).toSeconds() / 60.0;
            prepLeft = Math.max(1, config.prepMinutes() - spent);
        }
        double toRestaurant = riderLat == null ? 0 : travelMinutes(Geo.km(riderLat, riderLng, restLat, restLng));
        return (int) Math.ceil(Math.max(prepLeft, toRestaurant)
                + travelMinutes(Geo.km(restLat, restLng, dropLat, dropLng)));
    }

    public Integer minutes(CustomerOrder o, Double riderLat, Double riderLng) {
        return minutes(o.status, o.restaurantLat, o.restaurantLng, o.dropLat, o.dropLng, riderLat, riderLng, o.acceptedAt);
    }
}
