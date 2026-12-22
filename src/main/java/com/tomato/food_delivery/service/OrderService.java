package com.tomato.food_delivery.service;

import com.tomato.food_delivery.config.AppProperties;
import com.tomato.food_delivery.dto.*;
import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import com.tomato.food_delivery.exception.ApiException;
import com.tomato.food_delivery.repository.*;
import com.tomato.food_delivery.security.CurrentUser;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final MenuItemRepository menu;
    private final RestaurantProfileRepository restaurants;
    private final OrderStatusHistoryRepository history;
    private final IdempotencyRepository idempotency;
    private final RiderOfferRepository offers;
    private final RiderAssignmentRepository assignments;
    private final RiderProfileRepository riders;
    private final OutboxRepository outbox;
    private final IdGenerator ids;
    private final EtaService eta;
    private final RiderLocationService locations;
    private final ApplicationEventPublisher events;
    private final AppProperties props;

    public OrderService(OrderRepository orders, OrderItemRepository items, MenuItemRepository menu,
            RestaurantProfileRepository restaurants, OrderStatusHistoryRepository history,
            IdempotencyRepository idempotency, RiderOfferRepository offers, RiderAssignmentRepository assignments,
            RiderProfileRepository riders, OutboxRepository outbox, IdGenerator ids, EtaService eta,
            RiderLocationService locations, ApplicationEventPublisher events, AppProperties props) {
        this.orders = orders; this.items = items; this.menu = menu; this.restaurants = restaurants;
        this.history = history; this.idempotency = idempotency; this.offers = offers;
        this.assignments = assignments; this.riders = riders; this.outbox = outbox; this.ids = ids;
        this.eta = eta; this.locations = locations; this.events = events; this.props = props;
    }

    @Transactional
    public Responses.Order create(CurrentUser user, String key, Requests.CreateOrder req) {
        if (key == null || key.isBlank() || key.length() > 128) {
            throw ApiException.bad("Idempotency-Key header is required (max 128 characters)");
        }
        String hash = hash(req.toString());
        if (!idempotency.claim(user.id(), key, hash)) {
            var existing = idempotency.find(user.id(), key);
            if (!existing.requestHash().equals(hash)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED",
                        "This key was already used with a different request");
            }
            return view(find(existing.orderId()));
        }
        RestaurantProfile restaurant = restaurants.findById(req.restaurantId())
                .orElseThrow(() -> ApiException.notFound("Restaurant"));
        List<Requests.Item> requested = req.items();
        if (requested == null || requested.isEmpty()) {
            if (!props.evalEnabled()) throw ApiException.bad("items must not be empty");
            // Evaluation mode only: fall back to the restaurant's first menu item.
            requested = menu.findByRestaurantId(restaurant.userId).stream().limit(1)
                    .map(m -> new Requests.Item(m.id, 1)).toList();
            if (requested.isEmpty()) throw ApiException.bad("Restaurant has no menu");
        }

        CustomerOrder o = new CustomerOrder();
        o.id = ids.next("ORD");
        o.customerId = user.id();
        o.restaurantId = restaurant.userId;
        o.status = OrderStatus.PENDING_PAYMENT;
        o.restaurantLat = restaurant.latitude;
        o.restaurantLng = restaurant.longitude;
        o.dropLat = req.latitude() != null ? req.latitude() : restaurant.latitude + 0.01;
        o.dropLng = req.longitude() != null ? req.longitude() : restaurant.longitude + 0.01;

        BigDecimal total = BigDecimal.ZERO;
        List<OrderItem> lines = new ArrayList<>();
        for (Requests.Item item : requested) {
            MenuItem m = menu.findById(item.menuItemId())
                    .filter(x -> x.restaurantId.equals(restaurant.userId) && x.available)
                    .orElseThrow(() -> ApiException.bad("Unknown menu item " + item.menuItemId()));
            total = total.add(m.price.multiply(BigDecimal.valueOf(item.quantity())));
            OrderItem line = new OrderItem();
            line.orderId = o.id;
            line.menuItemId = m.id;
            line.quantity = item.quantity();
            line.unitPrice = m.price;
            lines.add(line);
        }
        o.total = total;
        o = orders.saveAndFlush(o);
        items.saveAll(lines);
        idempotency.link(user.id(), key, o.id);
        record(o, user.id());
        return view(o);
    }

    @Transactional
    public Responses.Order changeStatus(CurrentUser user, String orderId, OrderStatus next) {
        CustomerOrder o = orders.lock(orderId).orElseThrow(() -> ApiException.notFound("Order"));
        authorize(user, o, next);
        // PLACED is reachable only through the payment webhook.
        if (next == OrderStatus.PLACED || !o.status.canTransitionTo(next)) {
            throw ApiException.conflict("ILLEGAL_TRANSITION", "Cannot move from " + o.status + " to " + next);
        }
        if (next == OrderStatus.PICKED_UP && o.riderId == null) {
            throw ApiException.conflict("NO_RIDER", "No rider is assigned yet");
        }
        o.status = next;
        Instant now = Instant.now();
        if (next == OrderStatus.ACCEPTED) o.acceptedAt = now;
        if (next == OrderStatus.READY) {
            o.readyAt = now;
            OutboxEvent event = new OutboxEvent();   // same transaction as the status change
            event.orderId = o.id;
            outbox.save(event);
        }
        if (next == OrderStatus.PICKED_UP) o.pickedUpAt = now;
        if (next == OrderStatus.DELIVERED) o.deliveredAt = now;
        if (next.isTerminal()) release(o);
        record(o, user.id());
        return view(o);
    }

    private void authorize(CurrentUser user, CustomerOrder o, OrderStatus next) {
        boolean allowed = switch (user.role()) {
            case ADMIN -> true;
            case RESTAURANT -> o.restaurantId.equals(user.id())
                    && (next == OrderStatus.ACCEPTED || next == OrderStatus.READY || next == OrderStatus.CANCELLED);
            case RIDER -> user.id().equals(o.riderId)
                    && (next == OrderStatus.PICKED_UP || next == OrderStatus.DELIVERED);
            case CUSTOMER -> o.customerId.equals(user.id()) && next == OrderStatus.CANCELLED
                    && (o.status == OrderStatus.PENDING_PAYMENT || o.status == OrderStatus.PLACED);
        };
        if (!allowed) throw ApiException.forbidden();
    }

    /** Lock order is always order first, then rider, so transactions cannot deadlock each other. */
    private void release(CustomerOrder o) {
        offers.cancelPending(o.id);
        if (o.riderId != null) {
            RiderProfile rider = riders.lock(o.riderId).orElseThrow();
            rider.activeOrders--;
            assignments.release(o.id);
        }
    }

    public void record(CustomerOrder o, String actorId) {
        OrderStatusHistory h = new OrderStatusHistory();
        h.orderId = o.id;
        h.status = o.status;
        h.actorId = actorId;
        history.save(h);
        events.publishEvent(new OrderChanged(o.id));
    }

    public CustomerOrder find(String id) {
        return orders.findById(id).orElseThrow(() -> ApiException.notFound("Order"));
    }

    /** Ownership check shared by GET order, tracking and AI support. */
    public CustomerOrder findVisible(CurrentUser user, String id) {
        CustomerOrder o = find(id);
        boolean visible = switch (user.role()) {
            case ADMIN -> true;
            case CUSTOMER -> o.customerId.equals(user.id());
            case RESTAURANT -> o.restaurantId.equals(user.id());
            case RIDER -> user.id().equals(o.riderId);
        };
        if (!visible) throw ApiException.forbidden();
        return o;
    }

    public List<Responses.Order> mine(CurrentUser user) {
        List<CustomerOrder> list = switch (user.role()) {
            case CUSTOMER -> orders.findTop100ByCustomerIdOrderByCreatedAtDesc(user.id());
            case RESTAURANT -> orders.findTop100ByRestaurantIdOrderByCreatedAtDesc(user.id());
            case RIDER -> orders.findByRiderIdAndStatusIn(user.id(), List.of(OrderStatus.READY, OrderStatus.PICKED_UP));
            case ADMIN -> orders.findTop200ByOrderByCreatedAtDesc();
        };
        return list.stream().map(o -> Responses.Order.of(o, null)).toList();
    }

    public Responses.Order view(CustomerOrder o) {
        var p = locations.position(o.riderId);
        return Responses.Order.of(o, eta.minutes(o, p == null ? null : p.getY(), p == null ? null : p.getX()));
    }

    private static String hash(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
