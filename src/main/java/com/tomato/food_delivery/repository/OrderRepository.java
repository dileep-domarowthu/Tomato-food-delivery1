package com.tomato.food_delivery.repository;

import com.tomato.food_delivery.entity.*;
import com.tomato.food_delivery.enums.*;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<CustomerOrder, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> lock(@Param("id") String id);

    List<CustomerOrder> findTop100ByCustomerIdOrderByCreatedAtDesc(String customerId);
    List<CustomerOrder> findTop100ByRestaurantIdOrderByCreatedAtDesc(String restaurantId);
    List<CustomerOrder> findTop200ByOrderByCreatedAtDesc();
    List<CustomerOrder> findByRiderIdAndStatusIn(String riderId, Collection<OrderStatus> statuses);
    long countByStatus(OrderStatus status);

    @Query(value = """
            select * from orders o
             where o.status = 'READY' and o.rider_id is null
               and (o.next_dispatch_at is null or o.next_dispatch_at <= :now)
               and not exists (select 1 from rider_offers f where f.order_id = o.id and f.status = 'PENDING')
             order by o.ready_at limit 100 for update skip locked""", nativeQuery = true)
    List<CustomerOrder> lockWaiting(@Param("now") Instant now);
}
