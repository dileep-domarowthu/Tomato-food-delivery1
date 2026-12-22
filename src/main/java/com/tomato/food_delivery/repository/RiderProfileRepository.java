package com.tomato.food_delivery.repository;

import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface RiderProfileRepository extends JpaRepository<RiderProfile, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RiderProfile r where r.userId = :id")
    Optional<RiderProfile> lock(@Param("id") String id);

    /** Returns empty if another transaction is already working with this rider. */
    @Query(value = "select * from rider_profiles where user_id = :id for update skip locked", nativeQuery = true)
    Optional<RiderProfile> lockIfFree(@Param("id") String id);
}
