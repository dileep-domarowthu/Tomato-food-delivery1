package com.tomato.food_delivery.repository;

import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface RiderAssignmentRepository extends JpaRepository<RiderAssignment, Long> {
    @Modifying
    @Query("update RiderAssignment a set a.active = false where a.orderId = :orderId and a.active = true")
    int release(@Param("orderId") String orderId);
}
