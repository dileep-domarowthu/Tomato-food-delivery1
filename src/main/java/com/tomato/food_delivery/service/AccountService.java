package com.tomato.food_delivery.service;

import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.Role;
import com.tomato.food_delivery.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates a user together with its role profile. */
@Service
public class AccountService {
    private final UserRepository users;
    private final CustomerProfileRepository customers;
    private final RestaurantProfileRepository restaurants;
    private final RiderProfileRepository riders;
    private final IdGenerator ids;

    public AccountService(UserRepository users, CustomerProfileRepository customers,
                          RestaurantProfileRepository restaurants, RiderProfileRepository riders, IdGenerator ids) {
        this.users = users;
        this.customers = customers;
        this.restaurants = restaurants;
        this.riders = riders;
        this.ids = ids;
    }

    @Transactional
    public User create(Role role, String email, String passwordHash, String name,
                       double lat, double lng, int capacity) {
        String prefix = switch (role) {
            case CUSTOMER -> "CUST";
            case RESTAURANT -> "REST";
            case RIDER -> "RIDER";
            case ADMIN -> "ADMIN";
        };
        User u = new User();
        u.id = ids.next(prefix);
        u.email = email != null ? email.toLowerCase() : u.id.toLowerCase() + "@eval.local";
        u.passwordHash = passwordHash;
        u.name = name != null ? name : u.id;
        u.role = role;
        users.saveAndFlush(u);
        if (role == Role.CUSTOMER) {
            CustomerProfile p = new CustomerProfile();
            p.userId = u.id;
            customers.save(p);
        } else if (role == Role.RESTAURANT) {
            RestaurantProfile p = new RestaurantProfile();
            p.userId = u.id;
            p.latitude = lat;
            p.longitude = lng;
            restaurants.save(p);
        } else if (role == Role.RIDER) {
            RiderProfile p = new RiderProfile();
            p.userId = u.id;
            p.capacity = capacity;
            riders.save(p);
        }
        return u;
    }
}
