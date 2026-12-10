package com.pfy.config;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(
        Jwt jwt,
        Cors cors,
        Seed seed,
        Admin admin,
        Shipping shipping,
        int maxQuantityPerLine,
        RateLimit rateLimit) {

    /** Delivery fee, waived when the items add up to at least {@code freeOver} (before any coupon). */
    public record Shipping(BigDecimal fee, BigDecimal freeOver) {
        public BigDecimal feeFor(BigDecimal subtotal) {
            return subtotal.compareTo(freeOver) >= 0 ? BigDecimal.ZERO.setScale(2) : fee.setScale(2, java.math.RoundingMode.HALF_UP);
        }
    }

    public record Jwt(String secret, int ttlHours) {}

    public record Cors(List<String> allowedOrigins) {}

    public record Seed(boolean enabled) {}

    public record Admin(String email, String password) {}

    /** Token bucket: {@code capacity} = burst, {@code refillPerSecond} = sustained rate. */
    public record Bucket(int capacity, double refillPerSecond) {}

    public record RateLimit(boolean enabled, boolean trustForwardHeader, Bucket general, Bucket auth, Bucket write) {}
}
