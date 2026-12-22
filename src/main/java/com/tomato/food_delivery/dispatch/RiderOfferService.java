package com.tomato.food_delivery.dispatch;

import com.tomato.food_delivery.dto.Responses;
import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import com.tomato.food_delivery.exception.ApiException;
import com.tomato.food_delivery.repository.*;
import com.tomato.food_delivery.service.OrderChanged;
import java.time.Instant;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderOfferService {
    private final RiderOfferRepository offers;
    private final OrderRepository orders;
    private final RiderProfileRepository riders;
    private final RiderAssignmentRepository assignments;
    private final ApplicationEventPublisher events;

    public RiderOfferService(RiderOfferRepository offers, OrderRepository orders, RiderProfileRepository riders,
                             RiderAssignmentRepository assignments, ApplicationEventPublisher events) {
        this.offers = offers;
        this.orders = orders;
        this.riders = riders;
        this.assignments = assignments;
        this.events = events;
    }

    public Responses.Offers list(String riderId) {
        return new Responses.Offers(offers.findOpen(riderId, Instant.now()).stream()
                .map(f -> new Responses.Offer(f.id, f.orderId)).toList());
    }

    @Transactional
    public Responses.Accepted accept(String riderId, String offerId) {
        String orderId = offers.findOrderId(offerId, riderId).orElseThrow(() -> ApiException.notFound("Offer"));
        CustomerOrder order = orders.lock(orderId).orElseThrow(() -> ApiException.notFound("Order"));
        RiderProfile rider = riders.lock(riderId).orElseThrow(() -> ApiException.notFound("Rider"));
        RiderOffer offer = offers.lock(offerId).orElseThrow(() -> ApiException.notFound("Offer"));

        if (offer.status == OfferStatus.ACCEPTED && riderId.equals(order.riderId)) {
            return new Responses.Accepted(offerId, orderId, "ACCEPTED");   // client retry
        }
        if (offer.status == OfferStatus.EXPIRED
                || offer.status == OfferStatus.PENDING && !offer.expiresAt.isAfter(Instant.now())) {
            throw ApiException.conflict("OFFER_EXPIRED", "The offer has expired");
        }
        if (offer.status != OfferStatus.PENDING || order.status != OrderStatus.READY || order.riderId != null) {
            throw ApiException.conflict("OFFER_UNAVAILABLE", "The order is no longer available");
        }
        if (rider.activeOrders >= rider.capacity) {
            throw ApiException.conflict("CAPACITY_REACHED", "You are at full capacity");
        }
        offer.status = OfferStatus.ACCEPTED;
        rider.activeOrders++;
        order.riderId = riderId;
        order.assignedAt = Instant.now();
        RiderAssignment a = new RiderAssignment();
        a.orderId = orderId;
        a.riderId = riderId;
        assignments.save(a);   // the partial unique index is the last line of defence
        events.publishEvent(new OrderChanged(orderId));
        return new Responses.Accepted(offerId, orderId, "ACCEPTED");
    }
}
