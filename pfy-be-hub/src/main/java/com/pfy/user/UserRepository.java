package com.pfy.user;

import java.sql.Timestamp;
import java.time.Instant;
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
import com.pfy.security.Role;

@Repository
public class UserRepository {

    /** Internal row incl. password hash; converted to {@link UserDto} before leaving the service layer. */
    public record UserRow(long id, String name, String email, String passwordHash, Role role, String phone,
                          String avatar, AddressDto address, boolean active, String status, Instant createdAt) {
        public UserDto toDto() {
            return new UserDto(Long.toString(id), name, email, role.wire(), avatar, phone, address, createdAt, active);
        }
    }

    private static final String COLS = "id, name, email, password_hash, role, phone, avatar, street, city, state, zip, "
            + "country, is_active, status, created_at";

    private static final RowMapper<UserRow> MAPPER = (rs, i) -> new UserRow(rs.getLong("id"), rs.getString("name"),
            rs.getString("email"), rs.getString("password_hash"), Role.from(rs.getString("role")),
            rs.getString("phone"), rs.getString("avatar"), address(rs), rs.getBoolean("is_active"),
            rs.getString("status"), rs.getTimestamp("created_at").toInstant());

    /**
     * Admin view. The per-user totals are correlated sub-selects: with a page size of at most 100 they stay cheap
     * (all are covered by indexes on orders.buyer_id, products.seller_id and order_items.seller_id) and they avoid
     * a second round trip per user. Cancelled and refunded orders never count as spend or sales.
     * The password hash is deliberately not selected.
     */
    private static final String ADMIN_SELECT = "SELECT u.id, u.name, u.email, u.role, u.phone, u.street, u.city, "
            + "u.state, u.zip, u.country, u.status, u.status_reason, u.status_changed_at, u.created_at, u.last_login_at, "
            + "(SELECT COUNT(*) FROM orders o WHERE o.buyer_id = u.id) AS orders_placed, "
            + "(SELECT COALESCE(SUM(o.total), 0) FROM orders o WHERE o.buyer_id = u.id "
            + "   AND o.status NOT IN ('cancelled', 'refunded')) AS total_spent, "
            + "(SELECT COUNT(*) FROM products p WHERE p.seller_id = u.id AND p.deleted = FALSE) AS products_listed, "
            + "(SELECT COALESCE(SUM(i.quantity), 0) FROM order_items i JOIN orders o ON o.id = i.order_id "
            + "   WHERE i.seller_id = u.id AND o.status NOT IN ('cancelled', 'refunded')) AS units_sold, "
            + "(SELECT COALESCE(SUM(i.unit_price * i.quantity), 0) FROM order_items i JOIN orders o ON o.id = i.order_id "
            + "   WHERE i.seller_id = u.id AND o.status NOT IN ('cancelled', 'refunded')) AS sales_revenue "
            + "FROM users u ";

    private static final RowMapper<AdminUserDto> ADMIN_MAPPER = (rs, i) -> new AdminUserDto(
            Long.toString(rs.getLong("id")), rs.getString("name"), rs.getString("email"), rs.getString("role"),
            rs.getString("phone"), address(rs), rs.getString("status"), rs.getString("status_reason"),
            instant(rs.getTimestamp("status_changed_at")), rs.getTimestamp("created_at").toInstant(),
            instant(rs.getTimestamp("last_login_at")), rs.getLong("orders_placed"), rs.getBigDecimal("total_spent"),
            rs.getLong("products_listed"), rs.getLong("units_sold"), rs.getBigDecimal("sales_revenue"));

    private static AddressDto address(java.sql.ResultSet rs) throws java.sql.SQLException {
        String street = rs.getString("street");
        if (street == null && rs.getString("city") == null) return null;
        return new AddressDto(street, rs.getString("city"), rs.getString("state"), rs.getString("zip"),
                rs.getString("country"));
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UserRow> findById(long id) {
        return jdbc.sql("SELECT " + COLS + " FROM users WHERE id = :id").param("id", id).query(MAPPER).optional();
    }

    public Optional<UserRow> findByEmail(String email) {
        return jdbc.sql("SELECT " + COLS + " FROM users WHERE email = :e").param("e", email).query(MAPPER).optional();
    }

    /** @throws org.springframework.dao.DuplicateKeyException if the email already exists */
    public long insert(String name, String email, String hash, Role role) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO users (name, email, password_hash, role, is_active, status, created_at) "
                        + "VALUES (:n, :e, :h, :r, TRUE, 'active', :c)")
                .param("n", name).param("e", email).param("h", hash).param("r", role.wire())
                .param("c", Timestamp.from(Instant.now()))
                .update(kh, "id");
        return kh.getKey().longValue();
    }

    public void updateProfile(long id, String name, String phone, String avatar, AddressDto a) {
        jdbc.sql("UPDATE users SET name = :n, phone = :p, avatar = :av, street = :s, city = :c, state = :st, "
                        + "zip = :z, country = :co WHERE id = :id")
                .param("n", name).param("p", phone).param("av", avatar)
                .param("s", a == null ? null : a.street()).param("c", a == null ? null : a.city())
                .param("st", a == null ? null : a.state()).param("z", a == null ? null : a.zip())
                .param("co", a == null ? null : a.country()).param("id", id)
                .update();
    }

    public void updatePassword(long id, String hash) {
        jdbc.sql("UPDATE users SET password_hash = :h WHERE id = :id").param("h", hash).param("id", id).update();
    }

    /** Sets active / inactive / blocked. {@code is_active} mirrors it so the rest of the app needs no changes. */
    public boolean setStatus(long id, String status, String reason) {
        return jdbc.sql("UPDATE users SET status = :s, is_active = :a, status_reason = :r, status_changed_at = :t "
                        + "WHERE id = :id")
                .param("s", status).param("a", "active".equals(status)).param("r", reason)
                .param("t", Timestamp.from(Instant.now())).param("id", id).update() == 1;
    }

    public void touchLogin(long id) {
        jdbc.sql("UPDATE users SET last_login_at = :t WHERE id = :id")
                .param("t", Timestamp.from(Instant.now())).param("id", id).update();
    }

    public boolean existsWithRole(Role role) {
        return jdbc.sql("SELECT COUNT(*) FROM users WHERE role = :r").param("r", role.wire()).query(Long.class).single() > 0;
    }

    public long count() {
        return jdbc.sql("SELECT COUNT(*) FROM users").query(Long.class).single();
    }

    public Optional<AdminUserDto> findAdminById(long id) {
        return jdbc.sql(ADMIN_SELECT + "WHERE u.id = :id").param("id", id).query(ADMIN_MAPPER).optional();
    }

    public PageResult<AdminUserDto> listAdmin(String role, String status, String search, int page, int limit) {
        StringBuilder where = new StringBuilder("WHERE 1=1");
        Map<String, Object> p = new HashMap<>();
        if (role != null && !role.isBlank()) {
            where.append(" AND u.role = :role");
            p.put("role", role.trim().toLowerCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND u.status = :status");
            p.put("status", status.trim().toLowerCase());
        }
        if (search != null && !search.isBlank()) {
            where.append(" AND (LOWER(u.name) LIKE :q ESCAPE '\\' OR u.email LIKE :q ESCAPE '\\')");
            p.put("q", "%" + escapeLike(search.trim().toLowerCase()) + "%");
        }
        long total = jdbc.sql("SELECT COUNT(*) FROM users u " + where).params(p).query(Long.class).single();
        p.put("limit", limit);
        p.put("offset", (long) (page - 1) * limit);
        List<AdminUserDto> items = jdbc.sql(ADMIN_SELECT + where
                        + " ORDER BY u.created_at DESC, u.id DESC LIMIT :limit OFFSET :offset")
                .params(p).query(ADMIN_MAPPER).list();
        return new PageResult<>(items, total, page, limit);
    }

    public static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
