package com.pfy.admin;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import com.pfy.report.ReportService;
import com.pfy.seller.SellerService;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.analytics.AnalyticsService;
import com.pfy.audit.AuditService;
import com.pfy.common.PageResult;
import com.pfy.coupon.CouponService;
import com.pfy.order.OrderDto;
import com.pfy.order.OrderService;
import com.pfy.product.ProductDto;
import com.pfy.product.ProductRequests;
import com.pfy.product.ProductService;
import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.security.Role;
import com.pfy.user.AdminUserDto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/admin")
@Requires({Role.ADMIN})
public class AdminController {

    public record StatusRequest(@NotBlank @Size(max = 10) String status, @Size(max = 300) String reason) {}

    public record NewCoupon(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 10) String kind,
                            @NotNull @DecimalMin("0.01") BigDecimal value, @DecimalMin("0") BigDecimal minOrder,
                            Integer maxUses, Instant expiresAt) {}

    public record ActiveRequest(@NotNull Boolean active) {}

    private final AdminUserService adminUsers;
    private final SellerService sellers;
    private final ReportService reports;
    private final AuditService audit;
    private final CouponService coupons;
    private final AnalyticsService analytics;
    private final ProductService products;
    private final OrderService orders;
    private final JdbcClient jdbc;
    private final com.pfy.notify.NotificationService notify;

    public AdminController(AdminUserService adminUsers, ProductService products, OrderService orders, JdbcClient jdbc,
                           AuditService audit, CouponService coupons, AnalyticsService analytics, SellerService sellers,
                           ReportService reports, com.pfy.notify.NotificationService notify) {
        this.notify = notify;
        this.sellers = sellers;
        this.reports = reports;
        this.audit = audit;
        this.coupons = coupons;
        this.analytics = analytics;
        this.adminUsers = adminUsers;
        this.products = products;
        this.orders = orders;
        this.jdbc = jdbc;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("usersByRole", counts("SELECT role AS k, COUNT(*) AS n FROM users GROUP BY role"));
        out.put("usersByStatus", counts("SELECT status AS k, COUNT(*) AS n FROM users GROUP BY status"));
        out.put("ordersByStatus", counts("SELECT status AS k, COUNT(*) AS n FROM orders GROUP BY status"));
        out.put("totalProducts", jdbc.sql("SELECT COUNT(*) FROM products WHERE deleted = FALSE").query(Long.class).single());
        out.put("activeProducts", jdbc.sql("SELECT COUNT(*) FROM products WHERE deleted = FALSE AND is_active = TRUE")
                .query(Long.class).single());
        out.put("revenueDelivered", jdbc.sql("SELECT COALESCE(SUM(total), 0) FROM orders WHERE status = 'delivered'")
                .query(BigDecimal.class).single());
        out.put("revenueOpen", jdbc.sql("SELECT COALESCE(SUM(total), 0) FROM orders "
                + "WHERE status IN ('pending','confirmed','processing','shipped')").query(BigDecimal.class).single());
        return out;
    }

    private Map<String, Long> counts(String sql) {
        Map<String, Long> m = new LinkedHashMap<>();
        jdbc.sql(sql).query((rs, i) -> m.put(rs.getString("k"), rs.getLong("n"))).list();
        return m;
    }

    // ---- users ----------------------------------------------------------------------------------------------

    @GetMapping("/users")
    public PageResult<AdminUserDto> listUsers(@RequestParam(required = false) String role,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) String search,
                                              @RequestParam(required = false) Integer page,
                                              @RequestParam(required = false) Integer limit) {
        return adminUsers.list(role, status, search, page, limit);
    }

    @GetMapping("/users/{id}")
    public AdminUserService.Detail userDetail(@PathVariable long id) {
        return adminUsers.detail(id);
    }

    @PatchMapping("/users/{id}/status")
    public AdminUserDto setStatus(AuthUser admin, @PathVariable long id, @Valid @RequestBody StatusRequest req) {
        AdminUserDto out = adminUsers.setStatus(admin, id, req.status(), req.reason());
        audit.record(admin, "user." + out.status(), out.name() + " <" + out.email() + "> (#" + id + ")", req.reason());
        notify.accountStatus(out.email(), out.name(), out.status(), req.reason());
        return out;
    }

    // ---- products -------------------------------------------------------------------------------------------

    @GetMapping("/products")
    public PageResult<ProductDto> listProducts(@RequestParam(required = false) String search,
                                               @RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer limit) {
        return products.adminList(search, page, limit);
    }

    @PatchMapping("/products/{id}/featured")
    public ProductDto setFeatured(AuthUser admin, @PathVariable long id, @Valid @RequestBody ProductRequests.Featured req) {
        ProductDto p = products.setFeatured(id, req.featured());
        audit.record(admin, req.featured() ? "product.featured" : "product.unfeatured", p.title() + " (#" + id + ")", null);
        return p;
    }

    // ---- coupons ---------------------------------------------------------------------------------------------

    @GetMapping("/coupons")
    public List<CouponService.Coupon> listCoupons() {
        return coupons.list();
    }

    @PostMapping("/coupons")
    @ResponseStatus(HttpStatus.CREATED)
    public CouponService.Coupon createCoupon(AuthUser admin, @Valid @RequestBody NewCoupon req) {
        CouponService.Coupon c = coupons.create(req.code(), req.kind().trim().toLowerCase(), req.value(), req.minOrder(),
                req.maxUses(), req.expiresAt());
        audit.record(admin, "coupon.created", c.code(), c.kind() + " " + c.value());
        return c;
    }

    @PatchMapping("/coupons/{id}/active")
    public CouponService.Coupon setCouponActive(AuthUser admin, @PathVariable long id, @Valid @RequestBody ActiveRequest req) {
        CouponService.Coupon c = coupons.setActive(id, req.active());
        audit.record(admin, req.active() ? "coupon.enabled" : "coupon.disabled", c.code(), null);
        return c;
    }

    // ---- traffic + audit -------------------------------------------------------------------------------------

    @GetMapping("/traffic")
    public AnalyticsService.Traffic traffic(@RequestParam(defaultValue = "14") int days) {
        return analytics.traffic(days);
    }

    @GetMapping("/audit")
    public PageResult<AuditService.Entry> auditLog(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer limit) {
        return audit.list(page, limit);
    }


    // ---- payouts ---------------------------------------------------------------------------------------------

    public record PayoutRequest(@NotNull Long sellerId, @NotNull @DecimalMin("0.01") BigDecimal amount, @Size(max = 200) String note) {}

    public record ReportDecision(@NotBlank @Size(max = 10) String decision, boolean hidePoster) {}

    @GetMapping("/payouts")
    public List<SellerService.Balance> payouts() {
        return sellers.allBalances();
    }

    @PostMapping("/payouts")
    @ResponseStatus(HttpStatus.CREATED)
    public SellerService.Balance recordPayout(AuthUser admin, @Valid @RequestBody PayoutRequest req) {
        SellerService.Balance b = sellers.recordPayout(req.sellerId(), req.amount(), req.note());
        audit.record(admin, "payout.recorded", b.sellerName() + " (#" + b.sellerId() + ")", req.amount() + (req.note() == null ? "" : " - " + req.note()));
        notify.payout(b.sellerEmail(), req.amount(), req.note(), b.balance());
        return b;
    }

    // ---- poster reports --------------------------------------------------------------------------------------

    @GetMapping("/reports")
    public PageResult<ReportService.Report> reports(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer limit) {
        return reports.list(status, page, limit);
    }

    @PatchMapping("/reports/{id}")
    public ReportService.Report decideReport(AuthUser admin, @PathVariable long id, @Valid @RequestBody ReportDecision req) {
        ReportService.Report r = reports.resolve(id, req.decision(), req.hidePoster());
        audit.record(admin, "report." + r.status(), r.productTitle() + " (#" + r.productId() + ")", req.hidePoster() ? "poster taken down" : null);
        return r;
    }

    // ---- CSV export (for spreadsheets) ---------------------------------------------------------------------------

    @GetMapping(value = "/export/users.csv", produces = "text/csv")
    public ResponseEntity<String> exportUsers() {
        List<List<Object>> rows = jdbc.sql("SELECT id, name, email, role, status, created_at, last_login_at FROM users ORDER BY id LIMIT 20000")
                .query((rs, i) -> List.<Object>of(rs.getLong("id"), rs.getString("name"), rs.getString("email"), rs.getString("role"),
                        rs.getString("status"), String.valueOf(rs.getTimestamp("created_at")),
                        rs.getTimestamp("last_login_at") == null ? "" : String.valueOf(rs.getTimestamp("last_login_at")))).list();
        return csv("users.csv", List.of("id", "name", "email", "role", "status", "created_at", "last_login_at"), rows);
    }

    @GetMapping(value = "/export/orders.csv", produces = "text/csv")
    public ResponseEntity<String> exportOrders() {
        List<List<Object>> rows = jdbc.sql("SELECT id, buyer_name, status, subtotal, discount, coupon_code, shipping, total, payment_method, created_at "
                        + "FROM orders ORDER BY id LIMIT 20000")
                .query((rs, i) -> List.<Object>of(rs.getLong("id"), rs.getString("buyer_name"), rs.getString("status"), rs.getBigDecimal("subtotal"),
                        rs.getBigDecimal("discount"), rs.getString("coupon_code") == null ? "" : rs.getString("coupon_code"),
                        rs.getBigDecimal("shipping"), rs.getBigDecimal("total"), rs.getString("payment_method"),
                        String.valueOf(rs.getTimestamp("created_at")))).list();
        return csv("orders.csv", List.of("id", "buyer", "status", "subtotal", "discount", "coupon", "shipping", "total", "payment", "created_at"), rows);
    }

    private static ResponseEntity<String> csv(String filename, List<String> header, List<List<Object>> rows) {
        StringBuilder sb = new StringBuilder(String.join(",", header)).append("\r\n");
        for (List<Object> r : rows) {
            sb.append(r.stream().map(AdminController::cell).collect(java.util.stream.Collectors.joining(","))).append("\r\n");
        }
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"" + filename + "\"")
                .header("Cache-Control", "no-store")
                .body(sb.toString());
    }

    /** Quotes the value, and defuses spreadsheet formulas (a name like =HYPERLINK(...) must not run when opened in Excel). */
    public static String cell(Object o) {
        String s = o == null ? "" : o.toString();
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0 && !s.matches("-?\\d+(\\.\\d+)?")) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    // ---- orders ---------------------------------------------------------------------------------------------

    @GetMapping("/orders")
    public PageResult<OrderDto> listOrders(@RequestParam(required = false) String status,
                                           @RequestParam(required = false) Integer page,
                                           @RequestParam(required = false) Integer limit) {
        return orders.all(status, page, limit);
    }
}
