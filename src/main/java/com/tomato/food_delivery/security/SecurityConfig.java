package com.tomato.food_delivery.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.food_delivery.config.AppProperties;
import com.tomato.food_delivery.exception.ApiError;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain chain(HttpSecurity http, JwtService jwt, ObjectMapper json, StringRedisTemplate redis,
                              AppProperties props) throws Exception {
        http.csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                // SSE completes through an ASYNC dispatch that was already authorised.
                .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                .requestMatchers("/api/auth/register", "/api/auth/login", "/api/payments/webhook", "/api/eval/**",
                        "/docs", "/docs/**", "/swagger-ui/**", "/v3/api-docs/**", "/actuator/health/**").permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> write(res, json, 401, "UNAUTHORIZED", "Missing or invalid token"))
                .accessDeniedHandler((req, res, ex) -> write(res, json, 403, "FORBIDDEN", "Your role cannot do this")))
            .addFilterBefore(new JwtAuthFilter(jwt), UsernamePasswordAuthenticationFilter.class);
        if (props.rateLimitEnabled()) {
            http.addFilterAfter(new RateLimitFilter(redis, json), JwtAuthFilter.class);
        }
        return http.build();
    }

    private static void write(HttpServletResponse res, ObjectMapper json, int status, String code, String message)
            throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        json.writeValue(res.getOutputStream(), ApiError.of(code, message));
    }
}
