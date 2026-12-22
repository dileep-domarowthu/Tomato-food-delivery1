
package com.tomato.food_delivery.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(String jwtSecret, String webhookSecret, boolean evalEnabled, String adminEmail,
                            String adminPassword, Dispatch dispatch, Eta eta, boolean rateLimitEnabled, Ai ai,
                            RiderLocation riderLocation) {
    public record Dispatch(double radiusKm, int offerSeconds, boolean batchingEnabled, boolean surgeEnabled) {}
    public record Eta(double speedKmph, double roadFactor, int prepMinutes) {}
    public record Ai(String apiKey, String model, String url) {}
    public record RiderLocation(int offlineSeconds) {}
}
