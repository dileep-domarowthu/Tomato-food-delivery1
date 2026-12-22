package com.tomato.food_delivery.repository;

import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {
    @Query(value = "select * from outbox_events where published_at is null order by id limit 100 for update skip locked", nativeQuery = true)
    List<OutboxEvent> lockBatch();
}
