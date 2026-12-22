package com.tomato.food_delivery.payment;

import com.fasterxml.jackson.databind.*;
import com.tomato.food_delivery.config.AppProperties;
import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.OrderStatus;
import com.tomato.food_delivery.exception.ApiException;
import com.tomato.food_delivery.repository.*;
import com.tomato.food_delivery.service.OrderService;
import com.tomato.food_delivery.util.Hmac;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {
    private final AppProperties props;
    private final ObjectMapper json;
    private final WebhookEventRepository webhookEvents;
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final OrderService orderService;

    public PaymentService(AppProperties props, ObjectMapper json, WebhookEventRepository webhookEvents,
                          OrderRepository orders, PaymentRepository payments, OrderService orderService) {
        this.props = props;
        this.json = json;
        this.webhookEvents = webhookEvents;
        this.orders = orders;
        this.payments = payments;
        this.orderService = orderService;
    }

    /** Verify first, then dedupe, then apply, all in one transaction. */
    @Transactional
    public Map<String, String> handle(String signature, byte[] raw) {
        if (!Hmac.verify(props.webhookSecret(), signature, raw, Instant.now().getEpochSecond(), 300)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE", "Signature is invalid or stale");
        }
        JsonNode body;
        try {
            body = json.readTree(raw);
        } catch (IOException e) {
            throw ApiException.bad("Body is not valid JSON");
        }
        String id = body.path("id").asText("");
        String type = body.path("type").asText("");
        if (id.isBlank() || id.length() > 100 || type.isBlank() || type.length() > 60) {
            throw ApiException.bad("id and type are required");
        }
        if (!webhookEvents.claim(id, type)) {
            throw ApiException.conflict("DUPLICATE_EVENT", "This event was already processed");
        }
        if (!type.equals("payment.succeeded")) return Map.of("result", "ignored");

        String orderId = body.path("data").path("order_id").asText("");
        JsonNode amountNode = body.path("data").path("amount");
        if (!amountNode.isNumber()) throw ApiException.bad("data.amount must be a number");
        BigDecimal amount = amountNode.decimalValue();
        CustomerOrder order = orders.lock(orderId).orElseThrow(() -> ApiException.notFound("Order"));
        if (order.total.compareTo(amount) != 0) {
            // Rolling back also releases the event id.
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "AMOUNT_MISMATCH", "Amount does not match the order total");
        }
        if (order.status != OrderStatus.PENDING_PAYMENT) return Map.of("result", "ignored");

        Payment p = new Payment();
        p.orderId = orderId;
        p.eventId = id;
        p.amount = amount;
        payments.save(p);
        order.status = OrderStatus.PLACED;
        order.paidAt = Instant.now();
        orderService.record(order, null);
        return Map.of("result", "processed");
    }
}
