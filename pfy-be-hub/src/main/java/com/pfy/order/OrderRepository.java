package com.pfy.order;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.pfy.common.PageResult;
import com.pfy.order.OrderDto.Item;
import com.pfy.order.OrderDto.ItemProduct;
import com.pfy.user.AddressDto;

@Repository
public class OrderRepository {

    public record NewItem(long productId, long sellerId, String title, String image, BigDecimal unitPrice,
                          int quantity, String size) {}

    private static final String COLS = "o.id, o.buyer_id, o.buyer_name, o.ship_street, o.ship_city, o.ship_state, "
            + "o.ship_zip, o.ship_country, o.status, o.subtotal, o.shipping, o.total, o.discount, o.coupon_code, o.payment_method, "
            + "o.tracking_number, o.created_at, o.updated_at";

    private static final RowMapper<OrderDto> MAPPER = (rs, i) -> new OrderDto(
            Long.toString(rs.getLong("id")), Long.toString(rs.getLong("buyer_id")), rs.getString("buyer_name"),
            List.of(),
            new AddressDto(rs.getString("ship_street"), rs.getString("ship_city"), rs.getString("ship_state"),
                    rs.getString("ship_zip"), rs.getString("ship_country")),
            rs.getString("status"), rs.getBigDecimal("subtotal"), rs.getBigDecimal("shipping"),
            rs.getBigDecimal("total"), rs.getBigDecimal("discount"), rs.getString("coupon_code"),
            rs.getString("payment_method"), rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant(), rs.getString("tracking_number"));

    public record Event(String status, Instant at) {}

    private final JdbcClient jdbc;

    public OrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long insert(long buyerId, String buyerName, AddressDto a, String status, BigDecimal subtotal,
                       BigDecimal shipping, BigDecimal total, BigDecimal discount, String couponCode,
                       String paymentMethod) {
        Timestamp now = Timestamp.from(Instant.now());
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO orders (buyer_id, buyer_name, ship_street, ship_city, ship_state, ship_zip, "
                        + "ship_country, status, subtotal, shipping, total, discount, coupon_code, payment_method, created_at, updated_at) "
                        + "VALUES (:b, :bn, :s, :c, :st, :z, :co, :status, :sub, :ship, :tot, :disc, :coupon, :pm, :now, :now)")
                .param("b", buyerId).param("bn", buyerName).param("s", a.street().trim()).param("c", a.city().trim())
                .param("st", a.state().trim()).param("z", a.zip().trim()).param("co", a.country().trim())
                .param("status", status).param("sub", subtotal).param("ship", shipping).param("tot", total)
                .param("disc", discount).param("coupon", couponCode).param("pm", paymentMethod).param("now", now)
                .update(kh, "id");
        long id = kh.getKey().longValue();
        addEvent(id, status, now);
        return id;
    }

    public void insertItems(long orderId, List<NewItem> items) {
        for (NewItem it : items) {
            jdbc.sql("INSERT INTO order_items (order_id, product_id, seller_id, title, image, unit_price, quantity, size) "
                            + "VALUES (:o, :p, :s, :t, :img, :price, :q, :size)")
                    .param("o", orderId).param("p", it.productId()).param("s", it.sellerId()).param("t", it.title())
                    .param("img", it.image()).param("price", it.unitPrice()).param("q", it.quantity())
                    .param("size", it.size()).update();
        }
    }

    public Optional<OrderDto> findById(long id) {
        return jdbc.sql("SELECT " + COLS + " FROM orders o WHERE o.id = :id").param("id", id).query(MAPPER).optional()
                .map(o -> attachItems(List.of(o)).get(0));
    }

    /** Filters are all optional. {@code sellerId} matches orders containing that seller's items and trims items to theirs. */
    public PageResult<OrderDto> list(Long buyerId, Long sellerId, String status, int page, int limit) {
        StringBuilder where = new StringBuilder("WHERE 1=1");
        Map<String, Object> p = new HashMap<>();
        if (buyerId != null) {
            where.append(" AND o.buyer_id = :buyer");
            p.put("buyer", buyerId);
        }
        if (sellerId != null) {
            where.append(" AND EXISTS (SELECT 1 FROM order_items i WHERE i.order_id = o.id AND i.seller_id = :seller)");
            p.put("seller", sellerId);
        }
        if (status != null) {
            where.append(" AND o.status = :status");
            p.put("status", status);
        }
        long total = jdbc.sql("SELECT COUNT(*) FROM orders o " + where).params(p).query(Long.class).single();
        p.put("limit", limit);
        p.put("offset", (long) (page - 1) * limit);
        List<OrderDto> orders = jdbc.sql("SELECT " + COLS + " FROM orders o " + where
                        + " ORDER BY o.created_at DESC, o.id DESC LIMIT :limit OFFSET :offset")
                .params(p).query(MAPPER).list();
        List<OrderDto> withItems = attachItems(orders);
        if (sellerId != null) {
            String sid = Long.toString(sellerId);
            withItems = withItems.stream()
                    .map(o -> o.withItems(o.items().stream().filter(it -> sid.equals(it.product().sellerId())).toList()))
                    .toList();
        }
        return new PageResult<>(withItems, total, page, limit);
    }

    /** Optimistic transition: succeeds only if the order is still in {@code from}, which also prevents double restocking. */
    public boolean transition(long id, String from, String to, String trackingNumber) {
        boolean ok = jdbc.sql("UPDATE orders SET status = :to, updated_at = :now, "
                        + "tracking_number = COALESCE(:track, tracking_number) WHERE id = :id AND status = :from")
                .param("to", to).param("now", Timestamp.from(Instant.now())).param("track", trackingNumber)
                .param("id", id).param("from", from).update() == 1;
        if (ok) addEvent(id, to, Timestamp.from(Instant.now()));
        return ok;
    }

    private void addEvent(long orderId, String status, Timestamp at) {
        jdbc.sql("INSERT INTO order_events (order_id, status, created_at) VALUES (:o, :s, :t)")
                .param("o", orderId).param("s", status).param("t", at).update();
    }

    public List<Event> events(long orderId) {
        return jdbc.sql("SELECT status, created_at FROM order_events WHERE order_id = :o ORDER BY created_at, id")
                .param("o", orderId).query((rs, i) -> new Event(rs.getString("status"), rs.getTimestamp("created_at").toInstant())).list();
    }

    /** Atomic stock decrement; returns false (and changes nothing) if there is not enough stock. */
    public boolean decrementStock(long productId, int qty) {
        return jdbc.sql("UPDATE products SET stock = stock - :q WHERE id = :id AND stock >= :q")
                .param("q", qty).param("id", productId).update() == 1;
    }

    public void restoreStock(long orderId) {
        List<long[]> lines = jdbc.sql("SELECT product_id, SUM(quantity) AS qty FROM order_items "
                        + "WHERE order_id = :o GROUP BY product_id ORDER BY product_id")
                .param("o", orderId)
                .query((rs, i) -> new long[] {rs.getLong("product_id"), rs.getLong("qty")}).list();
        for (long[] l : lines) {
            jdbc.sql("UPDATE products SET stock = stock + :q WHERE id = :id").param("q", l[1]).param("id", l[0]).update();
        }
    }

    public boolean sellerHasItemsIn(long orderId, long sellerId) {
        return jdbc.sql("SELECT COUNT(*) FROM order_items WHERE order_id = :o AND seller_id = :s")
                .param("o", orderId).param("s", sellerId).query(Long.class).single() > 0;
    }

    // ---------------------------------------------------------------------------------------------------------

    private List<OrderDto> attachItems(List<OrderDto> orders) {
        if (orders.isEmpty()) return orders;
        List<Long> ids = orders.stream().map(o -> Long.parseLong(o.id())).toList();
        Map<String, List<Item>> byOrder = new LinkedHashMap<>();
        jdbc.sql("SELECT id, order_id, product_id, seller_id, title, image, unit_price, quantity, size "
                        + "FROM order_items WHERE order_id IN (:ids) ORDER BY id")
                .param("ids", ids)
                .query((rs, i) -> {
                    List<String> images = rs.getString("image") == null ? List.of() : List.of(rs.getString("image"));
                    Item item = new Item(Long.toString(rs.getLong("id")),
                            new ItemProduct(Long.toString(rs.getLong("product_id")), rs.getString("title"),
                                    rs.getBigDecimal("unit_price"), images, Long.toString(rs.getLong("seller_id"))),
                            rs.getInt("quantity"), rs.getString("size"));
                    byOrder.computeIfAbsent(Long.toString(rs.getLong("order_id")), k -> new ArrayList<>()).add(item);
                    return item;
                }).list();
        return orders.stream().map(o -> o.withItems(byOrder.getOrDefault(o.id(), List.of()))).toList();
    }
}
