package com.tomato.food_delivery.repository;

import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface RiderOfferRepository extends JpaRepository<RiderOffer, String> {
    @Query("select f.orderId from RiderOffer f where f.id = :id and f.riderId = :riderId")
    Optional<String> findOrderId(@Param("id") String id, @Param("riderId") String riderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from RiderOffer f where f.id = :id")
    Optional<RiderOffer> lock(@Param("id") String id);

    @Query("select f from RiderOffer f where f.riderId = :riderId and f.status = com.tomato.food_delivery.enums.OfferStatus.PENDING and f.expiresAt > :now")
    List<RiderOffer> findOpen(@Param("riderId") String riderId, @Param("now") Instant now);

    boolean existsByOrderIdAndRiderId(String orderId, String riderId);
    boolean existsByOrderIdAndStatus(String orderId, OfferStatus status);

    @Modifying
    @Query("update RiderOffer f set f.status = com.tomato.food_delivery.enums.OfferStatus.EXPIRED where f.status = com.tomato.food_delivery.enums.OfferStatus.PENDING and f.expiresAt <= :now")
    int expire(@Param("now") Instant now);

    @Modifying
    @Query("update RiderOffer f set f.status = com.tomato.food_delivery.enums.OfferStatus.CANCELLED where f.orderId = :orderId and f.status = com.tomato.food_delivery.enums.OfferStatus.PENDING")
    int cancelPending(@Param("orderId") String orderId);
}
