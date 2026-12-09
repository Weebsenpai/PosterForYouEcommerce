package com.pfy.notify;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.pfy.mail.MailService;
import com.pfy.order.OrderDto;
import com.pfy.order.OrderRepository;
import com.pfy.user.AddressDto;

/**
 * Every email the shop sends, in one place: what triggers it, who gets it, what it says.
 * Nothing in here may throw into the caller: a missing address or provider problem must never break an order.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final int LOW_STOCK = 5;

    private final MailService mail;
    private final JdbcClient jdbc;
    private final OrderRepository orders;
    private final String site;
    private final Unsubscribe unsubscribe;

    public NotificationService(MailService mail, JdbcClient jdbc, OrderRepository orders,
                               @Value("${PFY_FRONTEND_URL:http://localhost:4200}") String frontendUrl, Unsubscribe unsubscribe) {
        this.unsubscribe = unsubscribe;
        this.mail = mail;
        this.jdbc = jdbc;
        this.orders = orders;
        this.site = frontendUrl.replaceAll("/+$", "");
    }

    // ---- account ------------------------------------------------------------------------------------------

    public void welcome(String name, String email, String role) {
        guard(() -> {
            String next = "seller".equals(role)
                    ? "Add your first poster here: " + site + "/seller/add-product"
                    : "Browse posters here: " + site + "/products";
            mail.send(email, "Welcome to PosterForYou", "Hi " + name + ",\n\nYour account is ready.\n\n" + next + "\n\nHappy to have you with us.");
        });
    }

    public void passwordReset(String email, String name, String link) {
        guard(() -> mail.send(email, "Reset your PosterForYou password", "Hi " + name + ",\n\nUse this link to choose a new password (valid for 30 minutes):\n"
                + link + "\n\nIf you did not ask for this, you can ignore this email."));
    }

    public void passwordChanged(String email, String name) {
        guard(() -> mail.send(email, "Your password was changed", "Hi " + name + ",\n\nThe password on your PosterForYou account was just changed.\n\n"
                + "If this was not you, reset it now: " + site + "/auth/forgot"));
    }

    public void accountStatus(String email, String name, String status, String reason) {
        guard(() -> {
            String why = reason == null || reason.isBlank() ? "" : "\n\nReason given: " + reason;
            switch (status) {
                case "blocked" -> mail.send(email, "Your PosterForYou account has been blocked", "Hi " + name + ",\n\nYour account has been blocked and you can no longer sign in." + why + "\n\nIf you think this is a mistake, reply to our support team: " + site + "/contact");
                case "inactive" -> mail.send(email, "Your PosterForYou account is inactive", "Hi " + name + ",\n\nYour account has been made inactive. You cannot sign in or sell until it is reactivated." + why + "\n\nQuestions? " + site + "/contact");
                case "active" -> mail.send(email, "Your PosterForYou account is active again", "Hi " + name + ",\n\nGood news: your account has been reinstated and you can sign in again.\n\n" + site + "/auth/login");
                default -> { }
            }
        });
    }

    // ---- orders -------------------------------------------------------------------------------------------

    /** An order is paid and confirmed: tell the buyer, and each seller what to ship. */
    public void orderConfirmed(long orderId) {
        guard(() -> {
            OrderDto o = orders.findById(orderId).orElse(null);
            if (o == null) return;
            String buyerEmail = emailOf(o.buyerId());
            StringBuilder b = new StringBuilder("Hi " + o.buyerName() + ",\n\nThanks for your order #" + o.id() + ".\n\n");
            o.items().forEach(i -> b.append("- ").append(i.product().title()).append(" (").append(i.size()).append(") x ").append(i.quantity())
                    .append("  ").append(rs(i.product().price().multiply(BigDecimal.valueOf(i.quantity())))).append('\n'));
            b.append("\nSubtotal: ").append(rs(o.subtotal()));
            if (o.discount() != null && o.discount().signum() > 0) b.append("\nCoupon ").append(o.couponCode()).append(": -").append(rs(o.discount()));
            b.append("\nShipping: ").append(rs(o.shipping())).append("\nTotal: ").append(rs(o.total()));
            b.append("\n\nDelivering to:\n").append(address(o.shippingAddress()));
            b.append("\n\nFollow your order: ").append(site).append("/buyer/orders");
            mail.send(buyerEmail, "Order #" + o.id() + " confirmed", b.toString());

            // one email per seller, listing only their items
            Map<String, StringBuilder> perSeller = new LinkedHashMap<>();
            o.items().forEach(i -> perSeller.computeIfAbsent(i.product().sellerId(), k -> new StringBuilder())
                    .append("- ").append(i.product().title()).append(" (").append(i.size()).append(") x ").append(i.quantity()).append('\n'));
            perSeller.forEach((sellerId, items) -> {
                String to = emailOf(sellerId);
                mail.send(to, "New order #" + o.id() + ": time to ship",
                        "You have a new paid order.\n\n" + items + "\nShip to:\n" + o.buyerName() + "\n" + address(o.shippingAddress())
                                + "\n\nMark it processing and shipped in your dashboard: " + site + "/seller");
            });
        });
    }

    /** shipped, delivered, cancelled, refunded. Other steps are not worth an email. */
    public void orderStatus(long orderId, String status) {
        guard(() -> {
            OrderDto o = orders.findById(orderId).orElse(null);
            if (o == null) return;
            String to = emailOf(o.buyerId());
            String hi = "Hi " + o.buyerName() + ",\n\n";
            switch (status) {
                case "shipped" -> mail.send(to, "Order #" + o.id() + " has shipped", hi + "Your order is on its way."
                        + (o.trackingNumber() == null ? "" : "\nTracking number: " + o.trackingNumber()) + "\n\nTrack it: " + site + "/buyer/orders");
                case "delivered" -> mail.send(to, "Order #" + o.id() + " was delivered", hi + "Your order has been delivered. We hope you love it.\n\n"
                        + "Enjoyed it? Leave a review on the poster page: " + site + "/products");
                case "cancelled" -> {
                    mail.send(to, "Order #" + o.id() + " was cancelled", hi + "Your order has been cancelled."
                           + ("razorpay".equals(o.paymentMethod()) ? "\n\nIf you had already paid, the amount will be refunded to your original payment method." : ""));
                    o.items().stream().map(i -> i.product().sellerId()).distinct().forEach(s ->
                            mail.send(emailOf(s), "Order #" + o.id() + " was cancelled", "The buyer cancelled order #" + o.id() + ". No need to ship it."));
                }
                case "refunded" -> mail.send(to, "Order #" + o.id() + " was refunded", hi + "Your order has been refunded: " + rs(o.total())
                        + ". It can take 5 to 7 working days to show in your account.");
                default -> { }
            }
        });
    }

    /** The 30-minute hold on an unpaid order ran out. */
    public void orderExpired(OrderDto o) {
        guard(() -> mail.send(emailOf(o.buyerId()), "Order #" + o.id() + " was not completed", "Hi " + o.buyerName() + ",\n\nWe did not receive your payment within 30 minutes, "
                + "so order #" + o.id() + " was cancelled and the posters were released.\n\nYou can order again any time: " + site + "/products"));
    }

    // ---- follow-ups the buyer can switch off or asked for ----------------------------------------------------------

    /** A cart left alone for a day. Marketing mail, so it carries a one-click unsubscribe link. */
    public void cartReminder(long userId, String email, String name, List<com.pfy.cart.CartService.Item> items) {
        guard(() -> {
            StringBuilder b = new StringBuilder("Hi " + name + ",\n\nYou left these posters in your cart:\n\n");
            BigDecimal sum = BigDecimal.ZERO;
            for (var i : items) {
                b.append("- ").append(i.title()).append(" (").append(i.size()).append(") x ").append(i.quantity()).append("  ")
                        .append(rs(i.price().multiply(BigDecimal.valueOf(i.quantity())))).append('\n');
                sum = sum.add(i.price().multiply(BigDecimal.valueOf(i.quantity())));
            }
            b.append("\nItems total: ").append(rs(sum)).append("\n\nPick up where you left off: ").append(site).append("/checkout")
                    .append("\n\nStock is limited, so we cannot hold them for you.")
                    .append("\n\nDo not want these reminders? Unsubscribe: ").append(unsubscribe.linkFor(userId));
            mail.send(email, "You left something in your cart", b.toString());
        });
    }

    /** Sent once to someone who asked to be told when a sold-out poster returns. */
    public void backInStock(String email, String name, String productId, String title) {
        guard(() -> mail.send(email, "\"" + title + "\" is back in stock", "Hi " + name + ",\n\nThe poster you were waiting for is available again:\n"
                + title + "\n\n" + site + "/products/" + productId + "\n\nStock is limited, so grab it while you can."));
    }

    // ---- money, moderation, alerts --------------------------------------------------------------------------------

    public void payout(String sellerEmail, BigDecimal amount, String note, BigDecimal stillOwed) {
        guard(() -> mail.send(sellerEmail, "Payout of " + rs(amount) + " sent",
                "We have sent you " + rs(amount) + (note == null || note.isBlank() ? "" : " (" + note + ")") + ".\n\nStill owed to you: " + rs(stillOwed)
                        + "\n\nDetails: " + site + "/seller"));
    }

    public void posterTakenDown(long productId) {
        guard(() -> jdbc.sql("SELECT p.title, u.email FROM products p JOIN users u ON u.id = p.seller_id WHERE p.id = :id").param("id", productId)
                .query((rs, i) -> new String[] {rs.getString("title"), rs.getString("email")}).optional()
                .ifPresent(r -> mail.send(r[1], "Your poster \"" + r[0] + "\" was taken down",
                        "After a report, your poster \"" + r[0] + "\" was removed from sale.\n\nIf you think this is a mistake, contact us: " + site + "/contact")));
    }

    public void reportFiled(long productId, String reason, String details) {
        guard(() -> {
            String title = jdbc.sql("SELECT title FROM products WHERE id = :id").param("id", productId).query(String.class).optional().orElse("a poster");
            tellAdmins("Poster reported: " + title, "\"" + title + "\" was reported for: " + reason + (details == null || details.isBlank() ? "" : "\nDetails: " + details)
                    + "\n\nReview it in the admin dashboard (Reports tab): " + site + "/admin");
        });
    }

    public void paidAfterCancel(long orderId, String paymentId) {
        guard(() -> tellAdmins("Refund needed: order #" + orderId, "Payment " + paymentId + " arrived for order #" + orderId + " after it was cancelled "
                + "(the 30-minute hold had expired). Please refund it in the Razorpay dashboard."));
    }

    /** One email a day per seller listing posters that are almost or completely out of stock. */
    @Scheduled(cron = "0 30 3 * * *") // 09:00 India time (the server runs in UTC)
    public void lowStockDigest() {
        guard(() -> {
            Map<String, StringBuilder> perSeller = new LinkedHashMap<>();
            jdbc.sql("SELECT u.email, p.title, p.stock FROM products p JOIN users u ON u.id = p.seller_id "
                            + "WHERE p.deleted = FALSE AND p.is_active = TRUE AND u.is_active = TRUE AND p.stock <= :max ORDER BY u.email, p.stock")
                    .param("max", LOW_STOCK)
                    .query((rs, i) -> new Object[] {rs.getString("email"), rs.getString("title"), rs.getInt("stock")}).list()
                    .forEach(r -> perSeller.computeIfAbsent((String) r[0], k -> new StringBuilder())
                            .append("- ").append(r[1]).append(": ").append((Integer) r[2] == 0 ? "sold out" : r[2] + " left").append('\n'));
            perSeller.forEach((email, lines) -> mail.send(email, "Posters running low", "These posters are almost or completely out of stock:\n\n" + lines
                    + "\nRestock them here: " + site + "/seller"));
        });
    }

    // ---- helpers ------------------------------------------------------------------------------------------

    private void tellAdmins(String subject, String body) {
        List<String> admins = jdbc.sql("SELECT email FROM users WHERE role = 'admin' AND is_active = TRUE").query(String.class).list();
        admins.forEach(a -> mail.send(a, subject, body));
    }

    private String emailOf(String userId) {
        return jdbc.sql("SELECT email FROM users WHERE id = :id").param("id", Long.parseLong(userId)).query(String.class).optional().orElse(null);
    }

    private static String rs(BigDecimal v) {
        return "₹" + v.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static String address(AddressDto a) {
        return a.street() + "\n" + a.city() + ", " + a.state() + " " + a.zip() + "\n" + a.country();
    }

    private void guard(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            log.warn("Notification failed: {}", e.toString());
        }
    }
}
