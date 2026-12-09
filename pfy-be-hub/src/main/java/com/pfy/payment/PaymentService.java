package com.pfy.payment;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfy.common.ApiException;
import com.pfy.coupon.CouponService;
import com.pfy.order.OrderDto;
import com.pfy.order.OrderRepository;
import com.pfy.user.UserRepository;

/**
 * Razorpay payments. The browser only opens the payment window; every decision is made here:
 * the amount is ours, and an order becomes confirmed only after a valid Razorpay signature
 * (from the browser's success callback) or a signed webhook.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    public static final String RAZORPAY = "razorpay";
    private static final Set<String> DEMO_METHODS = Set.of("card", "paypal");
    private static final int PENDING_MINUTES = 30;

    public record Config(boolean razorpay, String keyId, boolean demo) {}
    public record Init(String keyId, String razorpayOrderId, long amount, String currency, String name, String email) {}

    private final RazorpayGateway gateway;
    private final OrderRepository orders;
    private final UserRepository users;
    private final CouponService coupons;
    private final JdbcClient jdbc;
    private final ObjectMapper json;
    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;
    private final boolean demo;
    private final com.pfy.notify.NotificationService notify;

    public PaymentService(RazorpayGateway gateway, OrderRepository orders, UserRepository users, CouponService coupons,
                          JdbcClient jdbc, ObjectMapper json, com.pfy.notify.NotificationService notify,
                          @Value("${PFY_RAZORPAY_KEY_ID:${RAZOR_PAY_TEST_API_KEY:}}") String keyId,
                          @Value("${PFY_RAZORPAY_KEY_SECRET:${RAZOR_PAY_TEST_API_SECRET:}}") String keySecret,
                          @Value("${PFY_RAZORPAY_WEBHOOK_SECRET:}") String webhookSecret,
                          @Value("${app.payments.demo:true}") boolean demo) {
        this.gateway = gateway;
        this.notify = notify;
        this.orders = orders;
        this.users = users;
        this.coupons = coupons;
        this.jdbc = jdbc;
        this.json = json;
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.webhookSecret = webhookSecret;
        this.demo = demo;
    }

    public boolean razorpayEnabled() {
        return !keyId.isBlank() && !keySecret.isBlank();
    }

    public Config config() {
        return new Config(razorpayEnabled(), razorpayEnabled() ? keyId : null, demo);
    }

    /** Razorpay when configured; the old pretend methods only where demo mode is on (never in production). */
    public boolean isAllowed(String method) {
        return (RAZORPAY.equals(method) && razorpayEnabled()) || (demo && DEMO_METHODS.contains(method));
    }

    /** Online payments start unpaid ("pending"); demo methods are treated as paid straight away. */
    public String initialStatus(String method) {
        return RAZORPAY.equals(method) ? "pending" : "confirmed";
    }

    // ---- step 1: open a payment for an order --------------------------------------------------------------

    public Init init(long buyerId, long orderId) {
        OrderDto o = ownedPending(buyerId, orderId);
        long paise = o.total().movePointRight(2).longValueExact();
        String rzpOrder = jdbc.sql("SELECT razorpay_order_id FROM orders WHERE id = :id").param("id", orderId)
                .query(String.class).optional().orElse(null);
        if (rzpOrder == null) {
            rzpOrder = gateway.createOrder(paise, "pfy_" + orderId);
            jdbc.sql("UPDATE orders SET razorpay_order_id = :r WHERE id = :id").param("r", rzpOrder).param("id", orderId).update();
        }
        var u = users.findById(buyerId).orElseThrow();
        return new Init(keyId, rzpOrder, paise, "INR", u.name(), u.email());
    }

    // ---- step 2: the buyer's browser says "paid" (checked with the signature) ------------------------------

    @Transactional
    public OrderDto verify(long buyerId, long orderId, String rzpOrderId, String rzpPaymentId, String signature) {
        OrderDto o = orders.findById(orderId).filter(x -> x.buyerId().equals(Long.toString(buyerId)))
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        String stored = jdbc.sql("SELECT razorpay_order_id FROM orders WHERE id = :id").param("id", orderId).query(String.class).optional().orElse(null);
        if (stored == null || !stored.equals(rzpOrderId)) throw ApiException.badRequest("This payment does not belong to the order");
        if (!sameHex(hmac(keySecret, rzpOrderId + "|" + rzpPaymentId), signature)) {
            throw ApiException.badRequest("Payment could not be verified");
        }
        markPaid(orderId, rzpPaymentId);
        return orders.findById(orderId).orElse(o);
    }

    // ---- step 2b: Razorpay tells us directly (covers a buyer who closes the tab after paying) -------------------

    @Transactional
    public void webhook(String rawBody, String signature) {
        if (webhookSecret.isBlank()) throw new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Webhook not configured");
        if (signature == null || !sameHex(hmac(webhookSecret, rawBody), signature)) throw ApiException.badRequest("Bad signature");
        try {
            JsonNode root = json.readTree(rawBody);
            String event = root.path("event").asText();
            if (!event.equals("payment.captured") && !event.equals("order.paid")) return; // other events: acknowledge and ignore
            JsonNode pay = root.path("payload").path("payment").path("entity");
            String rzpOrder = pay.path("order_id").asText("");
            String payId = pay.path("id").asText("");
            long paise = pay.path("amount").asLong(-1);
            if (rzpOrder.isEmpty() || payId.isEmpty()) return;
            OrderDto o = jdbc.sql("SELECT id FROM orders WHERE razorpay_order_id = :r").param("r", rzpOrder).query(Long.class).optional()
                    .flatMap(orders::findById).orElse(null);
            if (o == null) { log.warn("Webhook for unknown Razorpay order {}", rzpOrder); return; }
            if (o.total().movePointRight(2).longValue() != paise) { log.error("Webhook amount {} does not match order {} total {}", paise, o.id(), o.total()); return; }
            markPaid(Long.parseLong(o.id()), payId);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw ApiException.badRequest("Malformed webhook");
        }
    }

    /** Idempotent: calling it twice (browser callback and webhook) is fine. */
    private void markPaid(long orderId, String paymentId) {
        OrderDto o = orders.findById(orderId).orElseThrow();
        if (o.status().equals("pending")) {
            if (!orders.transition(orderId, "pending", "confirmed", null)) return; // somebody else just did it
            notify.orderConfirmed(orderId);
        } else if (o.status().equals("cancelled")) {
            // Paid after the 30-minute hold expired: stock was released, so this needs a refund by hand.
            log.error("Order {} was paid ({}) after it was cancelled: refund the buyer in the Razorpay dashboard", orderId, paymentId);
            notify.paidAfterCancel(orderId, paymentId);
        }
        jdbc.sql("UPDATE orders SET razorpay_payment_id = COALESCE(razorpay_payment_id, :p), paid_at = COALESCE(paid_at, :t) WHERE id = :id")
                .param("p", paymentId).param("t", Timestamp.from(Instant.now())).param("id", orderId).update();
    }

    private OrderDto ownedPending(long buyerId, long orderId) {
        OrderDto o = orders.findById(orderId).filter(x -> x.buyerId().equals(Long.toString(buyerId)))
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        if (!RAZORPAY.equals(o.paymentMethod())) throw ApiException.badRequest("This order is not an online payment");
        if (!o.status().equals("pending")) throw ApiException.conflict("This order is already " + o.status());
        return o;
    }

    // ---- unpaid orders do not hold stock forever ----------------------------------------------------------------

    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void expireUnpaid() {
        Timestamp cutoff = Timestamp.from(Instant.now().minus(PENDING_MINUTES, ChronoUnit.MINUTES));
        List<Long> ids = jdbc.sql("SELECT id FROM orders WHERE status = 'pending' AND payment_method = 'razorpay' AND created_at < :c LIMIT 200")
                .param("c", cutoff).query(Long.class).list();
        for (long id : ids) {
            try {
                expireOne(id);
            } catch (RuntimeException e) {
                log.warn("Could not expire order {}", id, e);
            }
        }
    }

    @Transactional
    void expireOne(long id) {
        OrderDto o = orders.findById(id).orElse(null);
        if (o == null || !orders.transition(id, "pending", "cancelled", null)) return; // paid in the meantime
        orders.restoreStock(id);
        if (o.couponCode() != null) coupons.release(o.couponCode());
        notify.orderExpired(o);
    }

    // ---- crypto helpers --------------------------------------------------------------------------------------

    private static String hmac(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Constant-time comparison so the check cannot be guessed byte by byte. */
    private static boolean sameHex(String expected, String given) {
        if (given == null) return false;
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), given.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    /** Used by tests. */
    public static String signForTest(String secret, String data) {
        return hmac(secret, data);
    }
}
