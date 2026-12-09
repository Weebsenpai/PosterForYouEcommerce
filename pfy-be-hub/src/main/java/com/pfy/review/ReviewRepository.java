package com.pfy.review;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.pfy.common.PageResult;

@Repository
public class ReviewRepository {

    private static final RowMapper<ReviewDto> MAPPER = (rs, i) -> new ReviewDto(
            Long.toString(rs.getLong("id")), Long.toString(rs.getLong("product_id")),
            Long.toString(rs.getLong("user_id")), rs.getString("user_name"), rs.getInt("rating"),
            rs.getString("comment"), rs.getTimestamp("created_at").toInstant(), rs.getBoolean("verified"), List.of());

    public record Photo(String contentType, byte[] data) {}

    private static final String COLS = "id, product_id, user_id, user_name, rating, comment, created_at, verified";

    private final JdbcClient jdbc;

    public ReviewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResult<ReviewDto> list(long productId, int page, int limit) {
        long total = jdbc.sql("SELECT COUNT(*) FROM reviews WHERE product_id = :p").param("p", productId)
                .query(Long.class).single();
        List<ReviewDto> items = jdbc.sql("SELECT " + COLS + " FROM reviews WHERE product_id = :p "
                        + "ORDER BY created_at DESC, id DESC LIMIT :l OFFSET :o")
                .param("p", productId).param("l", limit).param("o", (long) (page - 1) * limit)
                .query(MAPPER).list();
        return new PageResult<>(attachPhotos(items), total, page, limit);
    }

    public Optional<ReviewDto> findById(long id) {
        return jdbc.sql("SELECT " + COLS + " FROM reviews WHERE id = :id").param("id", id).query(MAPPER).optional()
                .map(r -> attachPhotos(List.of(r)).get(0));
    }

    /** One query for the photo ids of a whole page of reviews. */
    private List<ReviewDto> attachPhotos(List<ReviewDto> reviews) {
        if (reviews.isEmpty()) return reviews;
        List<Long> ids = reviews.stream().map(r -> Long.parseLong(r.id())).toList();
        Map<String, List<String>> byReview = new HashMap<>();
        jdbc.sql("SELECT id, review_id FROM review_photos WHERE review_id IN (:ids) ORDER BY id").param("ids", ids)
                .query((rs, i) -> new String[] {Long.toString(rs.getLong("review_id")), Long.toString(rs.getLong("id"))}).list()
                .forEach(p -> byReview.computeIfAbsent(p[0], k -> new ArrayList<>()).add(p[1]));
        return reviews.stream().map(r -> r.withPhotos(byReview.getOrDefault(r.id(), List.of()))).toList();
    }

    public long photoCount(long reviewId) {
        return jdbc.sql("SELECT COUNT(*) FROM review_photos WHERE review_id = :r").param("r", reviewId).query(Long.class).single();
    }

    public long addPhoto(long reviewId, String contentType, byte[] data) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO review_photos (review_id, content_type, data, created_at) VALUES (:r, :c, :d, :t)")
                .param("r", reviewId).param("c", contentType).param("d", data).param("t", Timestamp.from(Instant.now())).update(kh, "id");
        return kh.getKey().longValue();
    }

    public Optional<Photo> photo(long id) {
        return jdbc.sql("SELECT content_type, data FROM review_photos WHERE id = :id").param("id", id)
                .query((rs, i) -> new Photo(rs.getString("content_type"), rs.getBytes("data"))).optional();
    }

    /** @throws org.springframework.dao.DuplicateKeyException when the user already reviewed this product */
    public long insert(long productId, long userId, String userName, int rating, String comment) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO reviews (product_id, user_id, user_name, rating, comment, created_at, verified) "
                        + "VALUES (:p, :u, :n, :r, :c, :t, TRUE)")
                .param("p", productId).param("u", userId).param("n", userName).param("r", rating)
                .param("c", comment).param("t", Timestamp.from(Instant.now()))
                .update(kh, "id");
        return kh.getKey().longValue();
    }

    public boolean delete(long id) {
        return jdbc.sql("DELETE FROM reviews WHERE id = :id").param("id", id).update() == 1;
    }

    /** Aggregates are maintained incrementally so product listings never need to scan reviews. */
    public void addToAggregate(long productId, int rating) {
        jdbc.sql("UPDATE products SET rating_sum = rating_sum + :r, review_count = review_count + 1, "
                        + "rating = ROUND((rating_sum + :r) / CAST(review_count + 1 AS DECIMAL(12,2)), 2) WHERE id = :id")
                .param("r", rating).param("id", productId).update();
    }

    public void removeFromAggregate(long productId, int rating) {
        jdbc.sql("UPDATE products SET rating_sum = rating_sum - :r, review_count = review_count - 1, "
                        + "rating = CASE WHEN review_count - 1 <= 0 THEN 0 "
                        + "ELSE ROUND((rating_sum - :r) / CAST(review_count - 1 AS DECIMAL(12,2)), 2) END WHERE id = :id")
                .param("r", rating).param("id", productId).update();
    }

    /** A review requires a delivered order that contains the product. */
    public boolean hasDeliveredPurchase(long userId, long productId) {
        return jdbc.sql("SELECT COUNT(*) FROM order_items i JOIN orders o ON o.id = i.order_id "
                        + "WHERE o.buyer_id = :u AND i.product_id = :p AND o.status = 'delivered'")
                .param("u", userId).param("p", productId).query(Long.class).single() > 0;
    }
}
