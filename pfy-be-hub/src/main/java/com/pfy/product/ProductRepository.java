package com.pfy.product;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfy.common.PageResult;
import com.pfy.user.UserRepository;

@Repository
public class ProductRepository {

    /** Search criteria. {@code sellerId} limits to one seller; {@code publicOnly} hides inactive products. */
    public record Query(String category, String search, BigDecimal minPrice, BigDecimal maxPrice, String sort,
                        int page, int limit, Long sellerId, boolean publicOnly) {}

    public record NewProduct(long sellerId, String title, String description, BigDecimal price, String category,
                             List<String> images, List<String> sizes, List<String> tags, int stock,
                             boolean featured, long ratingSum, int reviewCount) {}

    private static final String SELECT = "SELECT p.id, p.title, p.description, p.price, p.category, p.images_json, "
            + "p.sizes_json, p.tags_csv, p.seller_id, u.name AS seller_name, p.stock, p.rating, p.review_count, "
            + "p.is_active, p.is_featured, p.created_at, p.updated_at "
            + "FROM products p JOIN users u ON u.id = p.seller_id ";

    private static final Map<String, String> SORTS = Map.of(
            "newest", "p.created_at DESC, p.id DESC",
            "price-asc", "p.price ASC, p.id ASC",
            "price-desc", "p.price DESC, p.id DESC",
            "rating", "p.rating DESC, p.review_count DESC, p.id DESC",
            "popular", "p.review_count DESC, p.rating DESC, p.id DESC");

    private static final TypeReference<List<String>> STRINGS = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final ObjectMapper json;
    private final RowMapper<ProductDto> mapper;

    public ProductRepository(JdbcClient jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
        this.mapper = (rs, i) -> new ProductDto(
                Long.toString(rs.getLong("id")),
                rs.getString("title"),
                rs.getString("description"),
                rs.getBigDecimal("price"),
                readList(rs.getString("images_json")),
                rs.getString("category"),
                readList(rs.getString("sizes_json")),
                splitTags(rs.getString("tags_csv")),
                Long.toString(rs.getLong("seller_id")),
                rs.getString("seller_name"),
                rs.getInt("stock"),
                rs.getBigDecimal("rating").doubleValue(),
                rs.getInt("review_count"),
                rs.getBoolean("is_active"),
                rs.getBoolean("is_featured"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    public Optional<ProductDto> findById(long id) {
        return jdbc.sql(SELECT + "WHERE p.id = :id AND p.deleted = FALSE").param("id", id).query(mapper).optional();
    }

    /** Posters that shoppers may see (listed, not deleted, seller in good standing), in the order of {@code ids}. */
    public List<ProductDto> visibleByIds(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        List<ProductDto> found = jdbc.sql(SELECT + "WHERE p.id IN (:ids) AND p.deleted = FALSE AND p.is_active = TRUE AND u.is_active = TRUE")
                .param("ids", ids).query(mapper).list();
        Map<String, ProductDto> byId = new HashMap<>();
        found.forEach(p -> byId.put(p.id(), p));
        return ids.stream().map(i -> byId.get(Long.toString(i))).filter(java.util.Objects::nonNull).toList();
    }

    public List<ProductDto> featured(int limit) {
        return jdbc.sql(SELECT + "WHERE p.is_featured = TRUE AND p.is_active = TRUE AND u.is_active = TRUE AND p.deleted = FALSE "
                        + "ORDER BY p.created_at DESC, p.id DESC LIMIT :l")
                .param("l", limit).query(mapper).list();
    }

    public PageResult<ProductDto> search(Query q) {
        StringBuilder where = new StringBuilder("WHERE p.deleted = FALSE");
        Map<String, Object> params = new HashMap<>();
        if (q.publicOnly()) where.append(" AND p.is_active = TRUE AND u.is_active = TRUE"); // seller must be in good standing
        if (q.sellerId() != null) {
            where.append(" AND p.seller_id = :seller");
            params.put("seller", q.sellerId());
        }
        if (q.category() != null) {
            where.append(" AND p.category = :cat");
            params.put("cat", q.category());
        }
        if (q.minPrice() != null) {
            where.append(" AND p.price >= :min");
            params.put("min", q.minPrice());
        }
        if (q.maxPrice() != null) {
            where.append(" AND p.price <= :max");
            params.put("max", q.maxPrice());
        }
        if (q.search() != null && !q.search().isBlank()) {
            where.append(" AND (LOWER(p.title) LIKE :q ESCAPE '\\' OR p.tags_csv LIKE :q ESCAPE '\\')");
            params.put("q", "%" + UserRepository.escapeLike(q.search().trim().toLowerCase()) + "%");
        }

        long total = jdbc.sql("SELECT COUNT(*) FROM products p JOIN users u ON u.id = p.seller_id " + where).params(params).query(Long.class).single();
        String order = SORTS.getOrDefault(q.sort() == null ? "newest" : q.sort(), SORTS.get("newest"));
        params.put("limit", q.limit());
        params.put("offset", (long) (q.page() - 1) * q.limit());
        List<ProductDto> items = jdbc.sql(SELECT + where + " ORDER BY " + order + " LIMIT :limit OFFSET :offset")
                .params(params).query(mapper).list();
        return new PageResult<>(items, total, q.page(), q.limit());
    }

    public long insert(NewProduct p) {
        Timestamp now = Timestamp.from(Instant.now());
        KeyHolder kh = new GeneratedKeyHolder();
        long ratingTenths = p.reviewCount() == 0 ? 0 : p.ratingSum();
        BigDecimal rating = p.reviewCount() == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(ratingTenths).divide(BigDecimal.valueOf(p.reviewCount()), 2,
                        java.math.RoundingMode.HALF_UP);
        jdbc.sql("INSERT INTO products (seller_id, title, description, price, category, images_json, sizes_json, "
                        + "tags_csv, stock, rating_sum, review_count, rating, is_active, is_featured, deleted, "
                        + "created_at, updated_at) VALUES (:seller, :title, :desc, :price, :cat, :img, :sizes, :tags, "
                        + ":stock, :rsum, :rcount, :rating, TRUE, :feat, FALSE, :now, :now)")
                .param("seller", p.sellerId()).param("title", p.title()).param("desc", p.description())
                .param("price", p.price()).param("cat", p.category())
                .param("img", write(p.images())).param("sizes", write(p.sizes())).param("tags", toCsv(p.tags()))
                .param("stock", p.stock()).param("rsum", p.ratingSum()).param("rcount", p.reviewCount())
                .param("rating", rating).param("feat", p.featured()).param("now", now)
                .update(kh, "id");
        return kh.getKey().longValue();
    }

    public void update(long id, ProductDto merged) {
        jdbc.sql("UPDATE products SET title = :title, description = :desc, price = :price, category = :cat, "
                        + "images_json = :img, sizes_json = :sizes, tags_csv = :tags, stock = :stock, "
                        + "is_active = :active, updated_at = :now WHERE id = :id AND deleted = FALSE")
                .param("title", merged.title()).param("desc", merged.description()).param("price", merged.price())
                .param("cat", merged.category()).param("img", write(merged.images()))
                .param("sizes", write(merged.sizes())).param("tags", toCsv(merged.tags()))
                .param("stock", merged.stock()).param("active", merged.isActive())
                .param("now", Timestamp.from(Instant.now())).param("id", id)
                .update();
    }

    /** Soft delete: past orders keep referencing the product. */
    public boolean softDelete(long id) {
        return jdbc.sql("UPDATE products SET deleted = TRUE, is_active = FALSE, is_featured = FALSE, updated_at = :now "
                        + "WHERE id = :id AND deleted = FALSE")
                .param("now", Timestamp.from(Instant.now())).param("id", id).update() == 1;
    }

    public boolean setFeatured(long id, boolean featured) {
        return jdbc.sql("UPDATE products SET is_featured = :f WHERE id = :id AND deleted = FALSE")
                .param("f", featured).param("id", id).update() == 1;
    }

    /** False when the product's seller is inactive or blocked (their listings must not be sold or shown). */
    public boolean sellerActive(long productId) {
        return jdbc.sql("SELECT u.is_active FROM products p JOIN users u ON u.id = p.seller_id WHERE p.id = :id")
                .param("id", productId).query(Boolean.class).optional().orElse(false);
    }

    // ---- helpers -------------------------------------------------------------------------------------------

    private List<String> readList(String s) {
        try {
            return json.readValue(s, STRINGS);
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private String write(List<String> l) {
        try {
            return json.writeValueAsString(l);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String toCsv(List<String> tags) {
        return tags == null || tags.isEmpty() ? "" : "," + String.join(",", tags) + ",";
    }

    private static List<String> splitTags(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(",")).filter(s -> !s.isEmpty()).toList();
    }
}
