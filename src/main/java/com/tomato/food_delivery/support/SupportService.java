package com.tomato.food_delivery.support;

import com.tomato.food_delivery.dto.*;
import com.tomato.food_delivery.entity.CustomerOrder;
import com.tomato.food_delivery.enums.*;
import com.tomato.food_delivery.exception.ApiException;
import com.tomato.food_delivery.repository.OrderRepository;
import com.tomato.food_delivery.security.CurrentUser;
import com.tomato.food_delivery.service.OrderService;
import java.util.*;
import org.slf4j.*;
import org.springframework.stereotype.Service;

@Service
public class SupportService {
    private static final Logger log = LoggerFactory.getLogger(SupportService.class);

    private final OrderService orderService;
    private final OrderRepository orders;
    private final LlmClient llm;
    private final SupportTools tools;
    private final DelayClassificationService delays;

    public SupportService(OrderService orderService, OrderRepository orders, LlmClient llm, SupportTools tools,
                          DelayClassificationService delays) {
        this.orderService = orderService;
        this.orders = orders;
        this.llm = llm;
        this.tools = tools;
        this.delays = delays;
    }

    public Responses.Support ask(CurrentUser user, Requests.Ask request) {
        CustomerOrder order = request.orderId() != null
                ? orderService.findVisible(user, request.orderId())
                : orders.findTop100ByCustomerIdOrderByCreatedAtDesc(user.id()).stream().findFirst()
                        .orElseThrow(() -> ApiException.notFound("Order"));
        var delay = delays.classify(order);
        if (llm.enabled()) {
            try {
                var reply = llm.ask(request.question(), order);
                if (!reply.text().isBlank() && !reply.toolsUsed().isEmpty() && !contradicts(reply.text(), order)) {
                    return new Responses.Support(order.id, order.status, reply.text(), delay.late(),
                            delay.reason(), reply.toolsUsed(), "llm");
                }
            } catch (RuntimeException e) {
                log.warn("AI call failed, using the template answer: {}", e.getMessage());
            }
        }
        return template(order, delay);
    }

    /** Guard: reject an answer that claims the order reached a later state than it has. */
    private boolean contradicts(String answer, CustomerOrder o) {
        String a = answer.toLowerCase();
        return o.status != OrderStatus.DELIVERED && a.matches("(?s).*\\b(has been|was|is) delivered\\b.*")
                || o.status != OrderStatus.DELIVERED && o.status != OrderStatus.PICKED_UP
                        && a.matches("(?s).*\\b(has been|was|is) picked up\\b.*")
                || o.status != OrderStatus.CANCELLED && a.matches("(?s).*\\b(has been|was|is) cancell?ed\\b.*");
    }

    /** Works with no AI key: the same real data, fixed wording. */
    private Responses.Support template(CustomerOrder o, DelayClassificationService.Delay delay) {
        StringBuilder s = new StringBuilder("Order " + o.id + " is " + o.status.name() + ". ");
        s.append(o.riderId == null ? "No rider is assigned yet. " : "A rider is assigned. ");
        Integer minutes = orderService.view(o).etaMinutes();
        if (minutes != null) s.append("Estimated delivery in about ").append(minutes).append(" minutes. ");
        if (delay.late()) {
            s.append("It is running late: ").append(delay.reason().name().toLowerCase().replace('_', ' ')).append('.');
        } else if (!o.status.isTerminal()) {
            s.append("The records do not show a delay, so no delay reason can be determined.");
        }
        return new Responses.Support(o.id, o.status, s.toString().trim(), delay.late(), delay.reason(),
                List.of("getOrderStatus", "getAssignedRider", "calculateETA", "getDelayReason"), "template");
    }
}
