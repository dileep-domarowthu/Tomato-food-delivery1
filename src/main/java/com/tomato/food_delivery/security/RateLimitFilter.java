package com.tomato.food_delivery.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.food_delivery.exception.ApiError;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Fixed one-minute window per user (or IP when anonymous). */
public class RateLimitFilter extends OncePerRequestFilter {
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public RateLimitFilter(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = req.getRequestURI();
        String bucket = null;
        int limit = 0;
        if ("POST".equals(req.getMethod())) {
            if (path.equals("/api/auth/login")) { bucket = "login"; limit = 60; }
            else if (path.equals("/api/orders")) { bucket = "order"; limit = 600; }
            else if (path.equals("/api/support/ask")) { bucket = "support"; limit = 30; }
            else if (path.matches("/api/riders/[^/]+/location")) { bucket = "location"; limit = 60; }
        }
        if (bucket != null) {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            String who = auth != null && auth.getPrincipal() instanceof CurrentUser u ? u.id() : req.getRemoteAddr();
            String key = "rl:" + bucket + ":" + who + ":" + System.currentTimeMillis() / 60000;
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) redis.expire(key, Duration.ofMinutes(2));
            if (count != null && count > limit) {
                res.setStatus(429);
                res.setContentType("application/json");
                json.writeValue(res.getOutputStream(), ApiError.of("RATE_LIMITED", "Too many requests"));
                return;
            }
        }
        chain.doFilter(req, res);
    }
}
