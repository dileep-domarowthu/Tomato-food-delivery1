package com.tomato.food_delivery.service;

/** Published inside a transaction, handled only after it commits. */
public record OrderChanged(String orderId) {}
