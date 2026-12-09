package com.pfy.ratelimit;

import com.pfy.ratelimit.RateLimiter.Decision;

/** Classic token bucket: holds up to {@code capacity} tokens, refilled continuously; one request costs one token. */
final class TokenBucket {

    private final int capacity;
    private final double refillPerNano;
    private double tokens;
    private long lastNanos;

    TokenBucket(int capacity, double refillPerSecond, long nowNanos) {
        this.capacity = capacity;
        this.refillPerNano = refillPerSecond / 1_000_000_000.0;
        this.tokens = capacity;
        this.lastNanos = nowNanos;
    }

    synchronized Decision tryConsume(long nowNanos) {
        long elapsed = nowNanos - lastNanos;
        if (elapsed > 0) {
            tokens = Math.min(capacity, tokens + elapsed * refillPerNano);
            lastNanos = nowNanos;
        }
        if (tokens >= 1.0) {
            tokens -= 1.0;
            return new Decision(true, capacity, (int) tokens, 0);
        }
        long wait = refillPerNano > 0 ? (long) Math.ceil((1.0 - tokens) / refillPerNano / 1_000_000_000.0) : 60;
        return new Decision(false, capacity, 0, Math.max(1, wait));
    }

    synchronized boolean idleLongerThan(long nowNanos, long nanos) {
        return nowNanos - lastNanos > nanos;
    }
}
