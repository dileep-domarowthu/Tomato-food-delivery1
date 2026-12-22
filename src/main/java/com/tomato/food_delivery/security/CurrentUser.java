package com.tomato.food_delivery.security;

import com.tomato.food_delivery.enums.Role;

public record CurrentUser(String id, Role role) {}
