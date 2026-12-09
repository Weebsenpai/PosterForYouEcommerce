package com.pfy.security;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Remembers which users are disabled so a valid-but-old JWT stops working immediately,
 * without a database lookup on every request. In-memory => single instance; for a cluster,
 * keep the JWT lifetime short or move this set to Redis.
 */
@Component
public class UserStatusCache {

    private final Set<Long> blocked = ConcurrentHashMap.newKeySet();
    private final JdbcClient jdbc;

    public UserStatusCache(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @EventListener(ApplicationReadyEvent.class)
    void load() {
        blocked.addAll(jdbc.sql("SELECT id FROM users WHERE is_active = FALSE").query(Long.class).list());
    }

    public boolean isBlocked(long userId) {
        return blocked.contains(userId);
    }

    public void setActive(long userId, boolean active) {
        if (active) blocked.remove(userId);
        else blocked.add(userId);
    }
}
