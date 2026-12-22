package com.tomato.food_delivery.dispatch;

import com.tomato.food_delivery.config.AppProperties;
import com.tomato.food_delivery.entity.CustomerOrder;
import com.tomato.food_delivery.repository.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Moves work onto the Redis Stream: outbox relay, offer expiry and retry of waiting orders. */
@Component
public class DispatchQueue {
    public static final String STREAM = "dispatch:stream";

    private final OutboxRepository outbox;
    private final OrderRepository orders;
    private final RiderOfferRepository offers;
    private final StringRedisTemplate redis;
    private final boolean surge;

    public DispatchQueue(OutboxRepository outbox, OrderRepository orders, RiderOfferRepository offers,
                         StringRedisTemplate redis, AppProperties props) {
        this.outbox = outbox;
        this.orders = orders;
        this.offers = offers;
        this.redis = redis;
        this.surge = props.dispatch().surgeEnabled();
    }

    private void publish(String orderId) {
        redis.opsForStream().add(STREAM, Map.of("orderId", orderId));
    }

    /** If Redis is down the transaction rolls back and the event stays in the outbox. */
    @Scheduled(fixedDelay = 200)
    @Transactional
    public void relayOutbox() {
        for (var event : outbox.lockBatch()) {
            publish(event.orderId);
            event.publishedAt = Instant.now();
        }
    }

    @Scheduled(fixedDelay = 500)
    @Transactional
    public void expireOffers() {
        offers.expire(Instant.now());   // retryWaiting then moves the order to the next rider
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void retryWaiting() {
        List<CustomerOrder> waiting = new ArrayList<>(orders.lockWaiting(Instant.now()));
        if (surge) {
            // Surge: serve the busiest zone (roughly 2 km squares) first, oldest first within it.
            Map<String, Long> demand = waiting.stream().collect(Collectors.groupingBy(DispatchQueue::zone, Collectors.counting()));
            waiting.sort(Comparator.comparingLong((CustomerOrder o) -> -demand.get(zone(o))));
        }
        for (CustomerOrder o : waiting) {
            o.nextDispatchAt = Instant.now().plusSeconds(3);
            publish(o.id);
        }
    }

    private static String zone(CustomerOrder o) {
        return Math.round(o.restaurantLat * 50) + ":" + Math.round(o.restaurantLng * 50);
    }
}
