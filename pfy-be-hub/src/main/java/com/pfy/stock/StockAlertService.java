package com.pfy.stock;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.pfy.notify.NotificationService;

/**
 * Checks every couple of minutes for sold-out posters that have stock again (a seller restocked, or an unpaid order expired)
 * and tells the people who asked. Polling keeps every code path that changes stock free of notification logic.
 */
@Service
public class StockAlertService {

    private static final Logger log = LoggerFactory.getLogger(StockAlertService.class);

    private final JdbcClient jdbc;
    private final NotificationService notify;

    public StockAlertService(JdbcClient jdbc, NotificationService notify) {
        this.jdbc = jdbc;
        this.notify = notify;
    }

    @Scheduled(fixedDelay = 120_000, initialDelay = 90_000)
    public void sendDueAlerts() {
        try {
            List<Object[]> due = jdbc.sql("SELECT a.user_id, a.product_id, u.email, u.name, p.title FROM stock_alerts a "
                            + "JOIN products p ON p.id = a.product_id JOIN users u ON u.id = a.user_id "
                            + "WHERE a.notified_at IS NULL AND p.stock > 0 AND p.is_active = TRUE AND p.deleted = FALSE AND u.is_active = TRUE "
                            + "ORDER BY a.created_at LIMIT 200")
                    .query((rs, i) -> new Object[] {rs.getLong("user_id"), rs.getLong("product_id"), rs.getString("email"), rs.getString("name"), rs.getString("title")}).list();
            for (Object[] d : due) {
                int claimed = jdbc.sql("UPDATE stock_alerts SET notified_at = :t WHERE user_id = :u AND product_id = :p AND notified_at IS NULL")
                        .param("t", Timestamp.from(Instant.now())).param("u", d[0]).param("p", d[1]).update();
                if (claimed == 1) notify.backInStock((String) d[2], (String) d[3], Long.toString((Long) d[1]), (String) d[4]);
            }
        } catch (RuntimeException e) {
            log.warn("Stock alert run failed: {}", e.toString());
        }
    }
}
