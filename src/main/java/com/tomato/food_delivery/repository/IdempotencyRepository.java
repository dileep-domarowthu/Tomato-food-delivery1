package com.tomato.food_delivery.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class IdempotencyRepository {
    public record Entry(String requestHash, String orderId) {}

    private final JdbcTemplate jdbc;

    public IdempotencyRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** A concurrent request with the same key blocks here until the first one commits or rolls back. */
    public boolean claim(String customerId, String key, String hash) {
        return jdbc.update("insert into idempotency_keys(customer_id, idem_key, request_hash) values (?,?,?) on conflict do nothing",
                customerId, key, hash) == 1;
    }

    public Entry find(String customerId, String key) {
        return jdbc.queryForObject("select request_hash, order_id from idempotency_keys where customer_id = ? and idem_key = ?",
                (rs, i) -> new Entry(rs.getString(1), rs.getString(2)), customerId, key);
    }

    public void link(String customerId, String key, String orderId) {
        jdbc.update("update idempotency_keys set order_id = ? where customer_id = ? and idem_key = ?", orderId, customerId, key);
    }
}
