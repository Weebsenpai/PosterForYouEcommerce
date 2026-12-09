package com.pfy.cart;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfy.cart.CartController.Line;
import com.pfy.notify.NotificationService;

@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);
    private static final TypeReference<List<Line>> LINES = new TypeReference<>() {};

    /** What the reminder email shows for each cart line. */
    public record Item(String title, String size, int quantity, java.math.BigDecimal price, String productId) {}

    private final JdbcClient jdbc;
    private final ObjectMapper json;
    private final NotificationService notify;
    private final long remindAfterHours;

    public CartService(JdbcClient jdbc, ObjectMapper json, NotificationService notify,
                       @Value("${app.cart-reminder-hours:24}") long remindAfterHours) {
        this.jdbc = jdbc;
        this.json = json;
        this.notify = notify;
        this.remindAfterHours = remindAfterHours;
    }

    /** Saves the cart; an empty cart removes it. Saving identical contents again does not restart the clock. */
    public void save(long userId, List<Line> lines) {
        if (lines.isEmpty()) {
            jdbc.sql("DELETE FROM carts WHERE user_id = :u").param("u", userId).update();
            return;
        }
        String items;
        try {
            items = json.writeValueAsString(lines);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        Timestamp now = Timestamp.from(Instant.now());
        int changed = jdbc.sql("UPDATE carts SET items = :i, updated_at = :t, reminded_at = NULL WHERE user_id = :u AND items <> :i")
                .param("i", items).param("t", now).param("u", userId).update();
        if (changed == 0) {
            boolean exists = jdbc.sql("SELECT COUNT(*) FROM carts WHERE user_id = :u").param("u", userId).query(Long.class).single() > 0;
            if (!exists) jdbc.sql("INSERT INTO carts (user_id, items, updated_at) VALUES (:u, :i, :t)")
                    .param("u", userId).param("i", items).param("t", now).update();
        }
    }

    /**
     * One reminder per cart, only for carts left alone for a day (and not older than a week), only for active buyers who
     * have not switched marketing mail off and have not ordered since. Sold-out or removed posters are left out of the email.
     */
    @Scheduled(fixedDelay = 3_600_000, initialDelay = 300_000)
    public void remindAbandoned() {
        try {
            Timestamp before = Timestamp.from(Instant.now().minus(remindAfterHours, ChronoUnit.HOURS));
            Timestamp notOlder = Timestamp.from(Instant.now().minus(7, ChronoUnit.DAYS));
            List<Object[]> due = jdbc.sql("SELECT c.user_id, c.items, u.name, u.email FROM carts c JOIN users u ON u.id = c.user_id "
                            + "WHERE c.reminded_at IS NULL AND c.updated_at < :before AND c.updated_at > :old "
                            + "AND u.is_active = TRUE AND u.role = 'buyer' AND u.marketing_opt_out = FALSE "
                            + "AND NOT EXISTS (SELECT 1 FROM orders o WHERE o.buyer_id = c.user_id AND o.created_at > c.updated_at) "
                            + "ORDER BY c.updated_at LIMIT 100")
                    .param("before", before).param("old", notOlder)
                    .query((rs, i) -> new Object[] {rs.getLong("user_id"), rs.getString("items"), rs.getString("name"), rs.getString("email")}).list();
            for (Object[] d : due) {
                long userId = (Long) d[0];
                try {
                    List<Item> items = available(json.readValue((String) d[1], LINES));
                    jdbc.sql("UPDATE carts SET reminded_at = :t WHERE user_id = :u").param("t", Timestamp.from(Instant.now())).param("u", userId).update();
                    if (!items.isEmpty()) notify.cartReminder(userId, (String) d[3], (String) d[2], items);
                } catch (RuntimeException | JsonProcessingException e) {
                    log.warn("Cart reminder for user {} failed: {}", userId, e.toString());
                }
            }
        } catch (RuntimeException e) {
            log.warn("Cart reminder run failed: {}", e.toString());
        }
    }

    private List<Item> available(List<Line> lines) {
        return lines.stream().map(l -> jdbc.sql("SELECT id, title, price FROM products WHERE id = :id AND deleted = FALSE AND is_active = TRUE AND stock > 0")
                        .param("id", Long.parseLong(l.productId()))
                        .query((rs, i) -> new Item(rs.getString("title"), l.size(), l.quantity(), rs.getBigDecimal("price"), Long.toString(rs.getLong("id")))).optional())
                .flatMap(java.util.Optional::stream).toList();
    }
}
