package com.pfy.coupon;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.pfy.common.ApiException;

@Service
public class CouponService {

    public record Coupon(String id, String code, String kind, BigDecimal value, BigDecimal minOrder, Integer maxUses,
                         int usedCount, Instant expiresAt, boolean active, Instant createdAt) {}

    /** What a shopper may see: no ids, no usage counts. */
    public record Offer(String code, String kind, BigDecimal value, BigDecimal minOrder, Instant expiresAt) {}

    /** Result of applying a code to a subtotal. */
    public record Applied(String code, BigDecimal discount) {}

    private static final String COLS = "id, code, kind, amount, min_order, max_uses, used_count, expires_at, is_active, created_at";

    private final JdbcClient jdbc;

    public CouponService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Coupon map(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        Timestamp exp = rs.getTimestamp("expires_at");
        Number max = (Number) rs.getObject("max_uses");
        return new Coupon(Long.toString(rs.getLong("id")), rs.getString("code"), rs.getString("kind"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("min_order"), max == null ? null : max.intValue(),
                rs.getInt("used_count"), exp == null ? null : exp.toInstant(), rs.getBoolean("is_active"),
                rs.getTimestamp("created_at").toInstant());
    }

    private Optional<Coupon> byCode(String code) {
        return jdbc.sql("SELECT " + COLS + " FROM coupons WHERE code = :c").param("c", code).query(CouponService::map).optional();
    }

    public List<Coupon> list() {
        return jdbc.sql("SELECT " + COLS + " FROM coupons ORDER BY created_at DESC, id DESC").query(CouponService::map).list();
    }

    /** Coupons that can be used right now: switched on, not expired, not used up. */
    public List<Offer> activeOffers() {
        Instant now = Instant.now();
        return list().stream()
                .filter(c -> c.active() && (c.expiresAt() == null || c.expiresAt().isAfter(now))
                        && (c.maxUses() == null || c.usedCount() < c.maxUses()))
                .map(c -> new Offer(c.code(), c.kind(), c.value(), c.minOrder(), c.expiresAt()))
                .toList();
    }

    public Coupon create(String code, String kind, BigDecimal value, BigDecimal minOrder, Integer maxUses, Instant expiresAt) {
        String c = normalize(code);
        if (c.length() < 3) throw ApiException.badRequest("Code must be at least 3 letters or digits");
        if (!kind.equals("percent") && !kind.equals("flat")) throw ApiException.badRequest("Kind must be percent or flat");
        if (value.signum() <= 0) throw ApiException.badRequest("Value must be positive");
        if (kind.equals("percent") && value.compareTo(BigDecimal.valueOf(90)) > 0) {
            throw ApiException.badRequest("A percentage coupon cannot exceed 90%");
        }
        if (maxUses != null && maxUses < 1) throw ApiException.badRequest("Max uses must be at least 1");
        try {
            jdbc.sql("INSERT INTO coupons (code, kind, amount, min_order, max_uses, expires_at, created_at) "
                            + "VALUES (:c, :k, :v, :m, :mu, :e, :now)")
                    .param("c", c).param("k", kind).param("v", value).param("m", minOrder == null ? BigDecimal.ZERO : minOrder)
                    .param("mu", maxUses).param("e", expiresAt == null ? null : Timestamp.from(expiresAt))
                    .param("now", Timestamp.from(Instant.now())).update();
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw ApiException.conflict("A coupon with this code already exists");
        }
        return byCode(c).orElseThrow();
    }

    public Coupon setActive(long id, boolean active) {
        int n = jdbc.sql("UPDATE coupons SET is_active = :a WHERE id = :id").param("a", active).param("id", id).update();
        if (n == 0) throw ApiException.notFound("Coupon not found");
        return jdbc.sql("SELECT " + COLS + " FROM coupons WHERE id = :id").param("id", id).query(CouponService::map).single();
    }

    /** Checks the code against the subtotal without using it up (for the checkout preview). */
    public Applied preview(String code, BigDecimal subtotal) {
        return compute(lookup(code), subtotal);
    }

    /** Applies the code for real: counts one use atomically so a limited coupon cannot be over-redeemed. */
    public Applied redeem(String code, BigDecimal subtotal) {
        Coupon c = lookup(code);
        Applied a = compute(c, subtotal);
        int n = jdbc.sql("UPDATE coupons SET used_count = used_count + 1 WHERE id = :id "
                        + "AND (max_uses IS NULL OR used_count < max_uses)")
                .param("id", Long.parseLong(c.id())).update();
        if (n == 0) throw ApiException.conflict("This coupon has been fully used");
        return a;
    }

    /** Gives a use back, for an order that was never paid. */
    public void release(String code) {
        jdbc.sql("UPDATE coupons SET used_count = used_count - 1 WHERE code = :c AND used_count > 0").param("c", normalize(code)).update();
    }

    private Coupon lookup(String code) {
        String c = normalize(code);
        Coupon coupon = byCode(c).orElseThrow(() -> ApiException.badRequest("Invalid coupon code"));
        if (!coupon.active()) throw ApiException.badRequest("This coupon is not active");
        if (coupon.expiresAt() != null && coupon.expiresAt().isBefore(Instant.now())) throw ApiException.badRequest("This coupon has expired");
        if (coupon.maxUses() != null && coupon.usedCount() >= coupon.maxUses()) throw ApiException.badRequest("This coupon has been fully used");
        return coupon;
    }

    private static Applied compute(Coupon c, BigDecimal subtotal) {
        if (subtotal.compareTo(c.minOrder()) < 0) {
            throw ApiException.badRequest("Add items worth at least " + c.minOrder().stripTrailingZeros().toPlainString() + " to use this coupon");
        }
        BigDecimal discount = c.kind().equals("percent")
                ? subtotal.multiply(c.value()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : c.value();
        discount = discount.min(subtotal).setScale(2, RoundingMode.HALF_UP);
        return new Applied(c.code(), discount);
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().toUpperCase().replaceAll("[^A-Z0-9_-]", "");
    }
}
