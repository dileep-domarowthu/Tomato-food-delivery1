package com.tomato.food_delivery.enums;

public enum OrderStatus {
    PENDING_PAYMENT, PLACED, ACCEPTED, READY, PICKED_UP, DELIVERED, CANCELLED;

    /** The only legal moves. Cancellation is possible until the food is picked up. */
    public boolean canTransitionTo(OrderStatus next) {
        return switch (this) {
            case PENDING_PAYMENT -> next == PLACED || next == CANCELLED;
            case PLACED -> next == ACCEPTED || next == CANCELLED;
            case ACCEPTED -> next == READY || next == CANCELLED;
            case READY -> next == PICKED_UP || next == CANCELLED;
            case PICKED_UP -> next == DELIVERED;
            case DELIVERED, CANCELLED -> false;
        };
    }

    public boolean isTerminal() {
        return this == DELIVERED || this == CANCELLED;
    }
}
