package com.tomato.food_delivery.security;

import com.tomato.food_delivery.config.AppProperties;
import com.tomato.food_delivery.enums.Role;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final SecretKey key;

    public JwtService(AppProperties props) {
        key = Keys.hmacShaKeyFor(props.jwtSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String issue(String userId, Role role) {
        Instant now = Instant.now();
        return Jwts.builder().subject(userId).claim("role", role.name())
                .issuedAt(Date.from(now)).expiration(Date.from(now.plus(Duration.ofHours(24))))
                .signWith(key).compact();
    }

    public CurrentUser parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return new CurrentUser(claims.getSubject(), Role.valueOf(claims.get("role", String.class)));
    }
}
