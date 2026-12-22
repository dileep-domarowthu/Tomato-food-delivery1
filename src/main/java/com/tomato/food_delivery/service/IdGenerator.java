package com.tomato.food_delivery.service;

import com.tomato.food_delivery.repository.UserRepository;
import org.springframework.stereotype.Component;

@Component
public class IdGenerator {
    private final UserRepository users;

    public IdGenerator(UserRepository users) { this.users = users; }

    public String next(String prefix) { return prefix + users.nextId(); }
}
