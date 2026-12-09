package com.pfy.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.pfy.ratelimit.RateLimiter.Decision;

class TokenBucketTest {

    private static final long SEC = TimeUnit.SECONDS.toNanos(1);

    @Test
    void allowsBurstThenBlocks() {
        TokenBucket b = new TokenBucket(5, 1.0, 0);
        for (int i = 0; i < 5; i++) assertTrue(b.tryConsume(0).allowed(), "request " + i);
        Decision d = b.tryConsume(0);
        assertFalse(d.allowed());
        assertEquals(1, d.retryAfterSeconds());
        assertEquals(0, d.remaining());
    }

    @Test
    void refillsOverTimeButNeverAboveCapacity() {
        TokenBucket b = new TokenBucket(3, 1.0, 0);
        for (int i = 0; i < 3; i++) b.tryConsume(0);
        assertFalse(b.tryConsume(0).allowed());
        assertTrue(b.tryConsume(1 * SEC).allowed());   // one token back after 1s
        assertFalse(b.tryConsume(1 * SEC).allowed());
        for (int i = 0; i < 3; i++) assertTrue(b.tryConsume(1000 * SEC).allowed()); // capped at 3
        assertFalse(b.tryConsume(1000 * SEC).allowed());
    }

    @Test
    void reportsRetryAfterForSlowRefill() {
        TokenBucket b = new TokenBucket(1, 1.0 / 6, 0); // 10 per minute
        assertTrue(b.tryConsume(0).allowed());
        assertEquals(6, b.tryConsume(0).retryAfterSeconds());
    }

    @Test
    void isThreadSafe() throws Exception {
        TokenBucket b = new TokenBucket(1000, 0.0000001, 0);
        java.util.concurrent.atomic.AtomicInteger ok = new java.util.concurrent.atomic.AtomicInteger();
        Thread[] ts = new Thread[8];
        for (int t = 0; t < ts.length; t++) {
            ts[t] = new Thread(() -> {
                for (int i = 0; i < 500; i++) if (b.tryConsume(0).allowed()) ok.incrementAndGet();
            });
            ts[t].start();
        }
        for (Thread t : ts) t.join();
        assertEquals(1000, ok.get()); // exactly the capacity, never more
    }
}
