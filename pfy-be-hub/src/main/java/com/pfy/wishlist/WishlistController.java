package com.pfy.wishlist;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.common.ApiException;
import com.pfy.product.ProductDto;
import com.pfy.product.ProductRepository;
import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.security.Role;

@RestController
@RequestMapping("/api/wishlist")
@Requires({Role.BUYER})
public class WishlistController {

    private static final int MAX_ITEMS = 200;

    private final JdbcClient jdbc;
    private final ProductRepository products;

    public WishlistController(JdbcClient jdbc, ProductRepository products) {
        this.jdbc = jdbc;
        this.products = products;
    }

    /** Newest first; posters that are no longer visible (deleted, inactive, seller blocked) are left out. */
    @GetMapping
    public List<ProductDto> list(AuthUser user) {
        List<Long> ids = jdbc.sql("SELECT product_id FROM wishlist WHERE user_id = :u ORDER BY created_at DESC LIMIT :l")
                .param("u", user.id()).param("l", MAX_ITEMS).query(Long.class).list();
        return products.visibleByIds(ids);
    }

    @PutMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(AuthUser user, @PathVariable long productId) {
        if (products.findById(productId).filter(p -> p.isActive() && products.sellerActive(productId)).isEmpty()) {
            throw ApiException.notFound("Poster not found");
        }
        long have = jdbc.sql("SELECT COUNT(*) FROM wishlist WHERE user_id = :u").param("u", user.id()).query(Long.class).single();
        if (have >= MAX_ITEMS) throw ApiException.badRequest("Your wishlist is full");
        try {
            jdbc.sql("INSERT INTO wishlist (user_id, product_id, created_at) VALUES (:u, :p, :t)")
                    .param("u", user.id()).param("p", productId).param("t", Timestamp.from(Instant.now())).update();
        } catch (org.springframework.dao.DuplicateKeyException ignored) {
            // already saved: PUT is idempotent
        }
    }

    @DeleteMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(AuthUser user, @PathVariable long productId) {
        jdbc.sql("DELETE FROM wishlist WHERE user_id = :u AND product_id = :p").param("u", user.id()).param("p", productId).update();
    }
}
