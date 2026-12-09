package com.pfy.report;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.pfy.common.ApiException;
import com.pfy.common.PageResult;
import com.pfy.product.ProductService;

/** Shoppers can flag a poster; admins review and can take it down. */
@Service
public class ReportService {

    public static final Set<String> REASONS = Set.of("copyright", "offensive", "misleading", "spam", "other");

    public record Report(String id, String productId, String productTitle, boolean productActive, String reporterName,
                         String reason, String details, String status, Instant createdAt) {}

    private final JdbcClient jdbc;
    private final ProductService products;
    private final com.pfy.notify.NotificationService notify;

    public ReportService(JdbcClient jdbc, ProductService products, com.pfy.notify.NotificationService notify) {
        this.notify = notify;
        this.jdbc = jdbc;
        this.products = products;
    }

    public void create(long reporterId, long productId, String reasonIn, String details) {
        String reason = reasonIn == null ? "" : reasonIn.trim().toLowerCase();
        if (!REASONS.contains(reason)) throw ApiException.badRequest("Reason must be one of " + REASONS);
        long exists = jdbc.sql("SELECT COUNT(*) FROM products WHERE id = :id AND deleted = FALSE").param("id", productId)
                .query(Long.class).single();
        if (exists == 0) throw ApiException.notFound("Poster not found");
        try {
            jdbc.sql("INSERT INTO product_reports (product_id, reporter_id, reason, details, created_at) VALUES (:p, :r, :re, :d, :t)")
                    .param("p", productId).param("r", reporterId).param("re", reason)
                    .param("d", details == null || details.isBlank() ? null : details.trim())
                    .param("t", Timestamp.from(Instant.now())).update();
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("You have already reported this poster");
        }
        notify.reportFiled(productId, reason, details);
    }

    public PageResult<Report> list(String status, Integer page, Integer limit) {
        int p = PageResult.page(page), l = PageResult.limit(limit, 30, 100);
        String st = status == null || status.isBlank() ? null : status.trim().toLowerCase();
        if (st != null && !Set.of("open", "resolved", "dismissed").contains(st)) throw ApiException.badRequest("Unknown status");
        String where = st == null ? "" : "WHERE r.status = :st ";
        var count = jdbc.sql("SELECT COUNT(*) FROM product_reports r " + where);
        var rows = jdbc.sql("SELECT r.id, r.product_id, p.title, p.is_active, u.name AS reporter, r.reason, r.details, r.status, r.created_at "
                + "FROM product_reports r JOIN products p ON p.id = r.product_id JOIN users u ON u.id = r.reporter_id "
                + where + "ORDER BY CASE WHEN r.status = 'open' THEN 0 ELSE 1 END, r.created_at DESC, r.id DESC LIMIT :l OFFSET :o");
        if (st != null) { count = count.param("st", st); rows = rows.param("st", st); }
        long total = count.query(Long.class).single();
        List<Report> items = rows.param("l", l).param("o", (long) (p - 1) * l)
                .query((rs, n) -> new Report(Long.toString(rs.getLong("id")), Long.toString(rs.getLong("product_id")), rs.getString("title"),
                        rs.getBoolean("is_active"), rs.getString("reporter"), rs.getString("reason"), rs.getString("details"),
                        rs.getString("status"), rs.getTimestamp("created_at").toInstant())).list();
        return new PageResult<>(items, total, p, l);
    }

    /** Closes a report; optionally takes the poster off sale in the same step. */
    public Report resolve(long id, String decision, boolean hidePoster) {
        String st = decision == null ? "" : decision.trim().toLowerCase();
        if (!st.equals("resolved") && !st.equals("dismissed")) throw ApiException.badRequest("Decision must be resolved or dismissed");
        Long productId = jdbc.sql("SELECT product_id FROM product_reports WHERE id = :id").param("id", id).query(Long.class).optional()
                .orElseThrow(() -> ApiException.notFound("Report not found"));
        jdbc.sql("UPDATE product_reports SET status = :s WHERE id = :id").param("s", st).param("id", id).update();
        if (hidePoster) {
            jdbc.sql("UPDATE products SET is_active = FALSE WHERE id = :p").param("p", productId).update();
            products.invalidate();
            notify.posterTakenDown(productId);
        }
        return list(null, 1, 100).items().stream().filter(r -> r.id().equals(Long.toString(id))).findFirst().orElseThrow();
    }
}
