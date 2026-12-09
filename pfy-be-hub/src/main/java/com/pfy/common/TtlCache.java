package com.pfy.common;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Tiny bounded TTL cache for hot, read-mostly queries (product listings).
 * Absorbs "everyone opens the home page at once" spikes so they don't all hit the database.
 */
public class TtlCache {

    private record Entry(Object value, long expiresAtNanos) {}

    private final ConcurrentHashMap<String, Entry> map = new ConcurrentHashMap<>();
    private final long ttlNanos;
    private final int maxEntries;

    public TtlCache(long ttlMillis, int maxEntries) {
        this.ttlNanos = ttlMillis * 1_000_000L;
        this.maxEntries = maxEntries;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key, Supplier<T> loader) {
        long now = System.nanoTime();
        Entry e = map.get(key);
        if (e != null && e.expiresAtNanos - now > 0) {
            return (T) e.value;
        }
        T value = loader.get();
        if (map.size() >= maxEntries) {
            map.clear(); // crude but safe bound: arbitrary query strings cannot grow memory forever
        }
        map.put(key, new Entry(value, now + ttlNanos));
        return value;
    }

    public void clear() {
        map.clear();
    }
}
