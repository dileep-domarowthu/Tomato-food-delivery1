package com.tomato.food_delivery.service;

import com.tomato.food_delivery.config.AppProperties;
import com.tomato.food_delivery.dto.*;
import com.tomato.food_delivery.entity.User;
import com.tomato.food_delivery.enums.Role;
import com.tomato.food_delivery.exception.ApiException;
import com.tomato.food_delivery.repository.UserRepository;
import com.tomato.food_delivery.security.JwtService;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserRepository users;
    private final AccountService accounts;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AppProperties props;

    public AuthService(UserRepository users, AccountService accounts, PasswordEncoder encoder, JwtService jwt,
                       AppProperties props) {
        this.users = users;
        this.accounts = accounts;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
    }

    public Responses.Auth register(Requests.Register r) {
        if (r.role() == Role.ADMIN) throw ApiException.forbidden();
        if (users.findByEmail(r.email().toLowerCase()).isPresent()) {
            throw ApiException.conflict("EMAIL_TAKEN", "Email is already registered");
        }
        if (r.role() == Role.RESTAURANT && (r.latitude() == null || r.longitude() == null)) {
            throw ApiException.bad("Restaurants need latitude and longitude");
        }
        User u = accounts.create(r.role(), r.email(), encoder.encode(r.password()), r.name(),
                r.latitude() == null ? 0 : r.latitude(), r.longitude() == null ? 0 : r.longitude(),
                r.capacity() == null ? 2 : r.capacity());
        return new Responses.Auth(u.id, u.role, jwt.issue(u.id, u.role));
    }

    public Responses.Auth login(Requests.Login r) {
        User u = users.findByEmail(r.email().toLowerCase())
                .filter(x -> encoder.matches(r.password(), x.passwordHash))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Wrong email or password"));
        return new Responses.Auth(u.id, u.role, jwt.issue(u.id, u.role));
    }

    /** Seeds the single admin from environment variables. */
    @EventListener(ApplicationReadyEvent.class)
    public void seedAdmin() {
        if (props.adminEmail().isBlank() || props.adminPassword().isBlank()) return;
        if (users.findByEmail(props.adminEmail().toLowerCase()).isEmpty()) {
            accounts.create(Role.ADMIN, props.adminEmail(), encoder.encode(props.adminPassword()), "Admin", 0, 0, 1);
        }
    }
}
