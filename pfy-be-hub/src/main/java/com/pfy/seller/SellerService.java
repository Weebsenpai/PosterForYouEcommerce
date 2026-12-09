package com.pfy.seller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.pfy.common.ApiException;
import com.pfy.common.PageResult;
import com.pfy.product.ProductDto;
import com.pfy.product.ProductRepository;
import com.pfy.product.ProductRepository.Query;

/** Seller-facing numbers: sales charts, low stock, earnings/payouts, and the public artist page. */
@Service
public class SellerService {

    public record Day(String day, BigDecimal revenue, long units) {}
    public record Top(String productId, String title, long units, BigDecimal revenue) {}
    public record Low(String productId, String title, int stock) {}
    public record Stats(int days, BigDecimal revenue, long units, long orders, List<Day> perDay, List<Top> topProducts,
                        List<Low> lowStock) {}

    public record PayoutRow(String id, BigDecimal amount, String note, Instant createdAt) {}
    public record Balance(String sellerId, String sellerName, String sellerEmail, BigDecimal commissionPercent,
                          BigDecimal earned, BigDecimal commission, BigDecimal net, BigDecimal paid, BigDecimal balance) {}
    public record Payouts(Balance summary, List<PayoutRow> history) {}

    public record Artist(String id, String name, String avatar, Instant memberSince, long posters, long unitsSold,
                         PageResult<ProductDto> products) {}

    /** Sales counted for charts: everything except cancelled and refunded orders. */
    private static final String LIVE = "o.status NOT IN ('cancelled','refunded')";
    private static final int LOW_STOCK = 5;

    private final JdbcClient jdbc;
    private final ProductRepository products;
    private final BigDecimal commissionPercent;

    public SellerService(JdbcClient jdbc, ProductRepository products,
                         @Value("${app.commission-percent:10}") BigDecimal commissionPercent) {
        this.jdbc = jdbc;
        this.products = products;
        this.commissionPercent = commissionPercent;
    }

    public Stats stats(long sellerId, int daysIn) {
        int days = Math.max(1, Math.min(daysIn, 90));
        LocalDate start = LocalDate.now(ZoneOffset.UTC).minusDays(days - 1L);
        Timestamp since = Timestamp.from(start.atStartOfDay().toInstant(ZoneOffset.UTC));

        var rows = jdbc.sql("SELECT CAST(o.created_at AS DATE) AS d, SUM(i.unit_price * i.quantity) AS rev, SUM(i.quantity) AS u "
                        + "FROM order_items i JOIN orders o ON o.id = i.order_id "
                        + "WHERE i.seller_id = :s AND o.created_at >= :since AND " + LIVE + " GROUP BY CAST(o.created_at AS DATE)")
                .param("s", sellerId).param("since", since)
                .query((rs, n) -> new Object[] {rs.getDate("d").toLocalDate(), rs.getBigDecimal("rev"), rs.getLong("u")}).list();
        List<Day> perDay = new ArrayList<>();
        BigDecimal revenue = BigDecimal.ZERO;
        long units = 0;
        for (int i = 0; i < days; i++) {
            LocalDate day = start.plusDays(i);
            Object[] r = rows.stream().filter(x -> x[0].equals(day)).findFirst().orElse(null);
            BigDecimal rev = r == null ? BigDecimal.ZERO : (BigDecimal) r[1];
            long u = r == null ? 0 : (Long) r[2];
            perDay.add(new Day(day.toString(), rev.setScale(2, RoundingMode.HALF_UP), u));
            revenue = revenue.add(rev);
            units += u;
        }
        long orders = jdbc.sql("SELECT COUNT(DISTINCT o.id) FROM order_items i JOIN orders o ON o.id = i.order_id "
                        + "WHERE i.seller_id = :s AND o.created_at >= :since AND " + LIVE)
                .param("s", sellerId).param("since", since).query(Long.class).single();

        List<Top> top = jdbc.sql("SELECT i.product_id, MAX(i.title) AS title, SUM(i.quantity) AS u, SUM(i.unit_price * i.quantity) AS rev "
                        + "FROM order_items i JOIN orders o ON o.id = i.order_id "
                        + "WHERE i.seller_id = :s AND o.created_at >= :since AND " + LIVE
                        + " GROUP BY i.product_id ORDER BY rev DESC LIMIT 5")
                .param("s", sellerId).param("since", since)
                .query((rs, n) -> new Top(Long.toString(rs.getLong("product_id")), rs.getString("title"), rs.getLong("u"),
                        rs.getBigDecimal("rev").setScale(2, RoundingMode.HALF_UP))).list();

        List<Low> low = jdbc.sql("SELECT id, title, stock FROM products WHERE seller_id = :s AND deleted = FALSE AND is_active = TRUE "
                        + "AND stock <= :max ORDER BY stock, id LIMIT 20")
                .param("s", sellerId).param("max", LOW_STOCK)
                .query((rs, n) -> new Low(Long.toString(rs.getLong("id")), rs.getString("title"), rs.getInt("stock"))).list();
        return new Stats(days, revenue.setScale(2, RoundingMode.HALF_UP), units, orders, perDay, top, low);
    }

    // ---- payouts ------------------------------------------------------------------------------------------

    /** Earnings are counted when an order is delivered; the platform keeps {@code commissionPercent}. */
    public Balance balance(long sellerId) {
        var u = jdbc.sql("SELECT name, email FROM users WHERE id = :id").param("id", sellerId)
                .query((rs, n) -> new String[] {rs.getString("name"), rs.getString("email")}).optional()
                .orElseThrow(() -> ApiException.notFound("Seller not found"));
        return balanceFor(sellerId, u[0], u[1]);
    }

    private Balance balanceFor(long sellerId, String name, String email) {
        BigDecimal earned = jdbc.sql("SELECT COALESCE(SUM(i.unit_price * i.quantity), 0) FROM order_items i "
                        + "JOIN orders o ON o.id = i.order_id WHERE i.seller_id = :s AND o.status = 'delivered'")
                .param("s", sellerId).query(BigDecimal.class).single();
        BigDecimal paid = jdbc.sql("SELECT COALESCE(SUM(amount), 0) FROM payouts WHERE seller_id = :s")
                .param("s", sellerId).query(BigDecimal.class).single();
        return summarize(sellerId, name, email, earned, paid);
    }

    private Balance summarize(long sellerId, String name, String email, BigDecimal earned, BigDecimal paid) {
        BigDecimal commission = earned.multiply(commissionPercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal net = earned.subtract(commission).setScale(2, RoundingMode.HALF_UP);
        return new Balance(Long.toString(sellerId), name, email, commissionPercent, earned.setScale(2, RoundingMode.HALF_UP),
                commission, net, paid.setScale(2, RoundingMode.HALF_UP), net.subtract(paid).setScale(2, RoundingMode.HALF_UP));
    }

    public Payouts payouts(long sellerId) {
        List<PayoutRow> history = jdbc.sql("SELECT id, amount, note, created_at FROM payouts WHERE seller_id = :s "
                        + "ORDER BY created_at DESC, id DESC LIMIT 100")
                .param("s", sellerId)
                .query((rs, n) -> new PayoutRow(Long.toString(rs.getLong("id")), rs.getBigDecimal("amount"), rs.getString("note"),
                        rs.getTimestamp("created_at").toInstant())).list();
        return new Payouts(balance(sellerId), history);
    }

    /** Admin overview: every seller that has earned or been paid something. */
    public List<Balance> allBalances() {
        return jdbc.sql("SELECT u.id, u.name, u.email, "
                        + "COALESCE((SELECT SUM(i.unit_price * i.quantity) FROM order_items i JOIN orders o ON o.id = i.order_id "
                        + "          WHERE i.seller_id = u.id AND o.status = 'delivered'), 0) AS earned, "
                        + "COALESCE((SELECT SUM(p.amount) FROM payouts p WHERE p.seller_id = u.id), 0) AS paid "
                        + "FROM users u WHERE u.role IN ('seller','admin') ORDER BY u.name")
                .query((rs, n) -> summarize(rs.getLong("id"), rs.getString("name"), rs.getString("email"),
                        rs.getBigDecimal("earned"), rs.getBigDecimal("paid")))
                .list().stream().filter(b -> b.earned().signum() > 0 || b.paid().signum() > 0).toList();
    }

    /** Records money sent to a seller. Cannot exceed what is currently owed. */
    public Balance recordPayout(long sellerId, BigDecimal amount, String note) {
        Balance b = balance(sellerId);
        BigDecimal amt = amount.setScale(2, RoundingMode.HALF_UP);
        if (amt.signum() <= 0) throw ApiException.badRequest("Amount must be positive");
        if (amt.compareTo(b.balance()) > 0) throw ApiException.badRequest("That is more than the seller is owed (" + b.balance() + ")");
        jdbc.sql("INSERT INTO payouts (seller_id, amount, note, created_at) VALUES (:s, :a, :n, :t)")
                .param("s", sellerId).param("a", amt).param("n", note == null || note.isBlank() ? null : note.trim())
                .param("t", Timestamp.from(Instant.now())).update();
        return balance(sellerId);
    }

    // ---- public artist page -------------------------------------------------------------------------------

    public Artist artist(long id, Integer page, Integer limit) {
        var u = jdbc.sql("SELECT name, avatar, created_at, role, is_active FROM users WHERE id = :id").param("id", id)
                .query((rs, n) -> new Object[] {rs.getString("name"), rs.getString("avatar"), rs.getTimestamp("created_at").toInstant(),
                        rs.getString("role"), rs.getBoolean("is_active")}).optional().orElse(null);
        if (u == null || !(Boolean) u[4] || "buyer".equals(u[3])) throw ApiException.notFound("Artist not found");
        PageResult<ProductDto> list = products.search(new Query(null, null, null, null, "newest",
                PageResult.page(page), PageResult.limit(limit, 12, 48), id, true));
        long sold = jdbc.sql("SELECT COALESCE(SUM(i.quantity), 0) FROM order_items i JOIN orders o ON o.id = i.order_id "
                        + "WHERE i.seller_id = :s AND o.status = 'delivered'").param("s", id).query(Long.class).single();
        return new Artist(Long.toString(id), (String) u[0], (String) u[1], (Instant) u[2], list.total(), sold, list);
    }
}
