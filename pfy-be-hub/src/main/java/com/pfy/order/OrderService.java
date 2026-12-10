package com.pfy.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pfy.common.ApiException;
import com.pfy.common.PageResult;
import com.pfy.config.AppProperties;
import com.pfy.coupon.CouponService;
import com.pfy.order.OrderRepository.NewItem;
import com.pfy.order.OrderRequests.Create;
import com.pfy.order.OrderRequests.Line;
import com.pfy.order.OrderRequests.StatusChange;
import com.pfy.product.ProductDto;
import com.pfy.product.ProductRepository;
import com.pfy.security.AuthUser;
import com.pfy.security.Role;
import com.pfy.user.UserRepository;

@Service
public class OrderService {

    /** Allowed order lifecycle. 'cancelled' and 'refunded' are terminal. */
    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "pending", Set.of("confirmed", "cancelled"),
            "confirmed", Set.of("processing", "cancelled"),
            "processing", Set.of("shipped", "cancelled"),
            "shipped", Set.of("delivered"),
            "delivered", Set.of("refunded"),
            "cancelled", Set.of(),
            "refunded", Set.of());

    /** Sellers fulfil orders; cancelling and refunding stay with the buyer (cancel) and admins. */
    private static final Set<String> SELLER_TARGETS = Set.of("processing", "shipped", "delivered");

    private final OrderRepository orders;
    private final ProductRepository products;
    private final UserRepository users;
    private final AppProperties props;
    private final CouponService coupons;
    private final com.pfy.payment.PaymentService payments;
    private final com.pfy.notify.NotificationService notify;

    public OrderService(OrderRepository orders, ProductRepository products, UserRepository users, AppProperties props,
                        CouponService coupons, com.pfy.payment.PaymentService payments,
                        com.pfy.notify.NotificationService notify) {
        this.notify = notify;
        this.coupons = coupons;
        this.payments = payments;
        this.orders = orders;
        this.products = products;
        this.users = users;
        this.props = props;
    }

    /**
     * Places an order. Everything that matters is decided here, not by the client: prices come from the database,
     * stock is decremented atomically (no overselling under concurrent checkouts) and the whole thing is one
     * transaction, so a failure on any line rolls back the stock taken for the earlier ones.
     */
    @Transactional
    public OrderDto create(AuthUser user, Create req) {
        if (!user.is(Role.BUYER)) throw ApiException.forbidden("Only buyer accounts can place orders");
        if (!req.shippingAddress().isComplete()) throw ApiException.badRequest("Shipping address is incomplete");
        String payment = req.paymentMethod().trim().toLowerCase();
        if (!payments.isAllowed(payment)) throw ApiException.badRequest("Unsupported payment method");
        String buyerName = users.findById(user.id())
                .orElseThrow(() -> ApiException.unauthorized("Account no longer exists")).name();

        // Merge duplicate lines; TreeMap => locks are always taken in product-id order (no deadlocks between buyers).
        Map<Long, ProductDto> loaded = new TreeMap<>();
        Map<Long, Integer> qtyByProduct = new TreeMap<>();
        Map<String, Integer> qtyByLine = new java.util.LinkedHashMap<>();
        for (Line l : req.items()) {
            long pid = parseId(l.productId());
            ProductDto p = loaded.computeIfAbsent(pid, id -> products.findById(id)
                    .filter(prod -> prod.isActive() && products.sellerActive(id))
                    .orElseThrow(() -> ApiException.badRequest("Product " + l.productId() + " is not available")));
            if (!p.sizes().contains(l.size())) {
                throw ApiException.badRequest("Size " + l.size() + " is not available for " + p.title());
            }
            qtyByLine.merge(pid + "|" + l.size(), l.quantity(), Integer::sum);
            qtyByProduct.merge(pid, l.quantity(), Integer::sum);
        }

        List<NewItem> items = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (var e : qtyByLine.entrySet()) {
            String[] k = e.getKey().split("\\|");
            ProductDto p = loaded.get(Long.parseLong(k[0]));
            int qty = e.getValue();
            if (qty > props.maxQuantityPerLine()) {
                throw ApiException.badRequest("Maximum " + props.maxQuantityPerLine() + " per item");
            }
            String image = p.images().isEmpty() ? null : p.images().get(0);
            items.add(new NewItem(Long.parseLong(p.id()), Long.parseLong(p.sellerId()), p.title(), image, p.price(),
                    qty, k[1]));
            subtotal = subtotal.add(p.price().multiply(BigDecimal.valueOf(qty)));
        }

        for (var e : qtyByProduct.entrySet()) {
            if (!orders.decrementStock(e.getKey(), e.getValue())) {
                throw ApiException.conflict("Not enough stock for \"" + loaded.get(e.getKey()).title() + "\"");
            }
        }

        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal shipping = props.shipping().feeFor(subtotal); // flat fee, free from the threshold up
        // Coupon: validated and counted inside this transaction, so a failure later rolls the use back too.
        BigDecimal discount = BigDecimal.ZERO.setScale(2);
        String couponCode = null;
        if (req.couponCode() != null && !req.couponCode().isBlank()) {
            CouponService.Applied applied = coupons.redeem(req.couponCode(), subtotal);
            discount = applied.discount();
            couponCode = applied.code();
        }
        BigDecimal total = subtotal.subtract(discount).add(shipping);
        // Payment gateway integration point: charge `total` here and only continue on success.
        long id = orders.insert(user.id(), buyerName, req.shippingAddress(), payments.initialStatus(payment), subtotal, shipping,
                total, discount, couponCode, payment);
        orders.insertItems(id, items);
        OrderDto created = orders.findById(id).orElseThrow();
        if ("confirmed".equals(created.status())) notify.orderConfirmed(id); // card/demo orders are paid at once; Razorpay ones are announced when the payment lands
        return created;
    }

    public PageResult<OrderDto> mine(AuthUser user, Integer page, Integer limit) {
        return orders.list(user.id(), null, null, PageResult.page(page), PageResult.limit(limit, 50, 100));
    }

    public PageResult<OrderDto> forSeller(AuthUser seller, String status, Integer page, Integer limit) {
        return orders.list(null, seller.id(), cleanStatus(status), PageResult.page(page), PageResult.limit(limit, 50, 100));
    }

    public PageResult<OrderDto> all(String status, Integer page, Integer limit) {
        return orders.list(null, null, cleanStatus(status), PageResult.page(page), PageResult.limit(limit, 50, 100));
    }

    /** Buyers see their own orders, sellers see orders containing their items, admins see everything. */
    public OrderDto get(AuthUser user, long id) {
        OrderDto o = orders.findById(id).orElseThrow(() -> ApiException.notFound("Order not found"));
        return switch (user.role()) {
            case ADMIN -> o;
            case BUYER -> {
                if (!o.buyerId().equals(Long.toString(user.id()))) throw ApiException.notFound("Order not found");
                yield o;
            }
            case SELLER -> {
                String sid = Long.toString(user.id());
                List<OrderDto.Item> mine = o.items().stream().filter(i -> sid.equals(i.product().sellerId())).toList();
                if (mine.isEmpty()) throw ApiException.notFound("Order not found");
                yield o.withItems(mine);
            }
        };
    }

    public java.util.List<OrderRepository.Event> events(AuthUser user, long id) {
        get(user, id); // access check: throws 404 unless the caller may see this order
        return orders.events(id);
    }

    @Transactional
    public OrderDto cancel(AuthUser user, long id) {
        OrderDto o = orders.findById(id).orElseThrow(() -> ApiException.notFound("Order not found"));
        if (!o.buyerId().equals(Long.toString(user.id()))) throw ApiException.notFound("Order not found");
        if (!Set.of("pending", "confirmed").contains(o.status())) {
            throw ApiException.conflict("An order that is " + o.status() + " can no longer be cancelled");
        }
        if (!orders.transition(id, o.status(), "cancelled", null)) {
            throw ApiException.conflict("Order changed, please refresh");
        }
        orders.restoreStock(id);
        if ("pending".equals(o.status()) && o.couponCode() != null) coupons.release(o.couponCode()); // never paid: give the coupon use back
        if (!"pending".equals(o.status())) notify.orderStatus(id, "cancelled"); // an unpaid order was never announced, so no cancellation notice
        return orders.findById(id).orElseThrow();
    }

    @Transactional
    public OrderDto changeStatus(AuthUser user, long id, StatusChange req) {
        String target = req.status().trim().toLowerCase();
        if (!TRANSITIONS.containsKey(target)) throw ApiException.badRequest("Unknown status: " + req.status());
        OrderDto o = orders.findById(id).orElseThrow(() -> ApiException.notFound("Order not found"));

        if (user.is(Role.SELLER)) {
            if (!orders.sellerHasItemsIn(id, user.id())) throw ApiException.notFound("Order not found");
            if (!SELLER_TARGETS.contains(target)) throw ApiException.forbidden("Sellers can only mark orders as processing, shipped or delivered");
        }
        if (!TRANSITIONS.get(o.status()).contains(target)) {
            throw ApiException.conflict("Cannot move an order from " + o.status() + " to " + target);
        }
        String tracking = req.trackingNumber() == null || req.trackingNumber().isBlank() ? null : req.trackingNumber().trim();
        if (!orders.transition(id, o.status(), target, tracking)) {
            throw ApiException.conflict("Order changed, please refresh");
        }
        if (target.equals("cancelled")) orders.restoreStock(id);
        if (!(target.equals("cancelled") && "pending".equals(o.status()))) notify.orderStatus(id, target);
        return orders.findById(id).orElseThrow();
    }

    private static String cleanStatus(String s) {
        if (s == null || s.isBlank()) return null;
        String v = s.trim().toLowerCase();
        if (!TRANSITIONS.containsKey(v)) throw ApiException.badRequest("Unknown status: " + s);
        return v;
    }

    private static long parseId(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("Invalid product id: " + s);
        }
    }
}
