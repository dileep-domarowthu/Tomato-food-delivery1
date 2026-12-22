
package com.tomato.food_delivery.service;

import com.tomato.food_delivery.config.AppProperties;
import java.time.Duration;
import java.util.*;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Redis only: a GPS ping never touches PostgreSQL. */
@Service
public class RiderLocationService {
    private static final String GEO = "riders:geo";
    private static final String SEEN = "riders:seen";

    public record Candidate(String riderId, double km) {}

    private final StringRedisTemplate redis;
    private final long offlineMs;

    public RiderLocationService(StringRedisTemplate redis, AppProperties properties) {
        this.redis = redis;
        this.offlineMs = Duration.ofSeconds(properties.riderLocation().offlineSeconds()).toMillis();

        if (properties.riderLocation().offlineSeconds() <= 0) {
            throw new IllegalArgumentException("Rider offline timeout must be greater than zero");
        }
    }

    public void update(String riderId, double lat, double lng) {
        redis.opsForGeo().add(GEO, new Point(lng, lat), riderId);
        redis.opsForZSet().add(SEEN, riderId, System.currentTimeMillis());
    }

    public boolean isOnline(String riderId) {
        Double seen = redis.opsForZSet().score(SEEN, riderId);
        return seen != null && System.currentTimeMillis() - seen.longValue() < offlineMs;
    }

    /** Null when the rider is offline or unknown. */
    public Point position(String riderId) {
        if (riderId == null || !isOnline(riderId)) return null;
        List<Point> points = redis.opsForGeo().position(GEO, riderId);
        return points == null || points.isEmpty() ? null : points.get(0);
    }

    public List<Candidate> nearest(double lat, double lng, double radiusKm) {
        var args = GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().sortAscending().limit(500);
        var results = redis.opsForGeo().search(GEO, GeoReference.fromCoordinate(lng, lat),
                new Distance(radiusKm, Metrics.KILOMETERS), args);
        List<Candidate> out = new ArrayList<>();
        if (results == null) return out;
        for (var r : results) {
            String id = r.getContent().getName();
            if (isOnline(id)) out.add(new Candidate(id, r.getDistance().getValue()));
        }
        return out;
    }

    public long onlineCount() {
        Long n = redis.opsForZSet().count(SEEN, System.currentTimeMillis() - offlineMs, Double.MAX_VALUE);
        return n == null ? 0 : n;
    }

    @Scheduled(fixedDelay = 5000)
    public void removeSilentRiders() {
        Set<String> stale = redis.opsForZSet().rangeByScore(SEEN, 0, System.currentTimeMillis() - offlineMs);
        if (stale == null || stale.isEmpty()) return;
        Object[] ids = stale.toArray();
        redis.opsForGeo().remove(GEO, stale.toArray(new String[0]));
        redis.opsForZSet().remove(SEEN, ids);
    }
}
