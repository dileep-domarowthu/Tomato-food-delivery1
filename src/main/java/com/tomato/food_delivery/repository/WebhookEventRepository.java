package com.tomato.food_delivery.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class WebhookEventRepository {
    private final JdbcTemplate jdbc;

    public WebhookEventRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** False means this event id was already processed (replay). */
    public boolean claim(String id, String type) {
        return jdbc.update("insert into webhook_events(id, type) values (?, ?) on conflict do nothing", id, type) == 1;
    }
}
