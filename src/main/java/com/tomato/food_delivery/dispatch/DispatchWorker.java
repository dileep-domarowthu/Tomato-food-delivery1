package com.tomato.food_delivery.dispatch;

import org.slf4j.*;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Stream consumer. Never runs inside an HTTP request. */
@Component
public class DispatchWorker {
    private static final Logger log = LoggerFactory.getLogger(DispatchWorker.class);
    private static final String GROUP = "dispatchers";

    private final StringRedisTemplate redis;
    private final DispatchService dispatch;
    private final String consumer = "worker-" + java.util.UUID.randomUUID();
    private boolean groupReady;

    public DispatchWorker(StringRedisTemplate redis, DispatchService dispatch) {
        this.redis = redis;
        this.dispatch = dispatch;
    }

    @SuppressWarnings("unchecked")
    @Scheduled(fixedDelay = 100)
    public void consume() {
        ensureGroup();
        try {
            var records = redis.opsForStream().read(Consumer.from(GROUP, consumer),
                    StreamReadOptions.empty().count(50),
                    StreamOffset.create(DispatchQueue.STREAM, ReadOffset.lastConsumed()));
            if (records == null) return;
            for (var record : records) {
                try {
                    dispatch.dispatch(String.valueOf(record.getValue().get("orderId")));
                } catch (RuntimeException e) {
                    log.warn("Dispatch failed, the retry job will pick it up: {}", e.getMessage());
                }
                redis.opsForStream().acknowledge(DispatchQueue.STREAM, GROUP, record.getId());
                redis.opsForStream().delete(DispatchQueue.STREAM, record.getId());
            }
        } catch (RuntimeException e) {
            groupReady = false;
            log.warn("Queue read failed: {}", e.getMessage());
        }
    }

    private void ensureGroup() {
        if (groupReady) return;
        try {
            redis.opsForStream().createGroup(DispatchQueue.STREAM, ReadOffset.from("0"), GROUP);
        } catch (RuntimeException e) {
            log.debug("Consumer group already exists: {}", e.getMessage());
        }
        groupReady = true;
    }
}
