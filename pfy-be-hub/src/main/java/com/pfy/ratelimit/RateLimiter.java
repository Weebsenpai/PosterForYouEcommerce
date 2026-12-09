package com.pfy.ratelimit;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.pfy.config.AppProperties;
import com.pfy.config.AppProperties.Bucket;

/**
 * In-memory, per-client rate limiter (token bucket). Lock-free lookup, one tiny lock per bucket.
 * Memory is bounded: idle buckets are evicted, and past {@link #MAX_KEYS} new clients share one overflow bucket.
 * In-memory means limits are per instance; with several instances behind a load balancer, either use sticky
 * routing or limit at the proxy (nginx limit_req, API gateway) and keep this as a safety net.
 */
@Component
public class RateLimiter {

    public enum Tier { GENERAL, AUTH, WRITE }

    public record Decision(boolean allowed, int limit, int remaining, long retryAfterSeconds) {}

    private static final int MAX_KEYS = 100_000;
    private static final long IDLE_NANOS = TimeUnit.MINUTES.toNanos(10);

    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    private final Map<Tier, Bucket> config = new EnumMap<>(Tier.class);

    public RateLimiter(AppProperties props) {
        config.put(Tier.GENERAL, props.rateLimit().general());
        config.put(Tier.AUTH, props.rateLimit().auth());
        config.put(Tier.WRITE, props.rateLimit().write());
    }

    public Decision check(Tier tier, String clientKey) {
        Bucket cfg = config.get(tier);
        long now = System.nanoTime();
        String key = tier.ordinal() + "|" + clientKey;
        TokenBucket bucket = buckets.get(key);
        if (bucket == null) {
            if (buckets.size() >= MAX_KEYS) key = tier.ordinal() + "|*overflow*";
            bucket = buckets.computeIfAbsent(key, k -> new TokenBucket(cfg.capacity(), cfg.refillPerSecond(), now));
        }
        return bucket.tryConsume(now);
    }

    @Scheduled(fixedDelay = 60_000)
    void evictIdle() {
        long now = System.nanoTime();
        buckets.values().removeIf(b -> b.idleLongerThan(now, IDLE_NANOS));
    }

    int size() {
        return buckets.size();
    }
}
