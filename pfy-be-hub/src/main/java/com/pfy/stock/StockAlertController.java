package com.pfy.stock;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.common.ApiException;
import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.security.Role;

/** "Tell me when this sold-out poster is back." The emails themselves go out from {@link StockAlertService}. */
@RestController
@RequestMapping("/api/products/{productId}/stock-alert")
@Requires({Role.BUYER})
public class StockAlertController {

    private final JdbcClient jdbc;

    public StockAlertController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public Map<String, Boolean> status(AuthUser user, @PathVariable long productId) {
        long n = jdbc.sql("SELECT COUNT(*) FROM stock_alerts WHERE user_id = :u AND product_id = :p AND notified_at IS NULL")
                .param("u", user.id()).param("p", productId).query(Long.class).single();
        return Map.of("subscribed", n > 0);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void subscribe(AuthUser user, @PathVariable long productId) {
        Integer stock = jdbc.sql("SELECT stock FROM products WHERE id = :p AND deleted = FALSE AND is_active = TRUE")
                .param("p", productId).query(Integer.class).optional().orElseThrow(() -> ApiException.notFound("Poster not found"));
        if (stock > 0) throw ApiException.conflict("This poster is in stock right now");
        Timestamp now = Timestamp.from(Instant.now());
        // asking again after an earlier alert was sent starts a fresh one
        int changed = jdbc.sql("UPDATE stock_alerts SET notified_at = NULL, created_at = :t WHERE user_id = :u AND product_id = :p")
                .param("t", now).param("u", user.id()).param("p", productId).update();
        if (changed == 0) jdbc.sql("INSERT INTO stock_alerts (user_id, product_id, created_at) VALUES (:u, :p, :t)")
                .param("u", user.id()).param("p", productId).param("t", now).update();
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(AuthUser user, @PathVariable long productId) {
        jdbc.sql("DELETE FROM stock_alerts WHERE user_id = :u AND product_id = :p").param("u", user.id()).param("p", productId).update();
    }
}
