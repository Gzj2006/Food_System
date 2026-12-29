package io.github.gzj2006.waimai.order;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.gzj2006.waimai.catalog.CatalogService;
import io.github.gzj2006.waimai.catalog.Page;
import io.github.gzj2006.waimai.web.ApiException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static io.github.gzj2006.waimai.web.ApiException.conflict;

@Service
@Transactional(readOnly = true)
public class OrderService {
    public enum State { PENDING_PAYMENT, PAID, PREPARING, DELIVERING, DELIVERED, COMPLETED, CANCELLED, REFUNDED }
    public record Brief(long id, String orderNo, long storeId, String storeName, State state,
                        long subtotalFen, long deliveryFeeFen, long totalFen, Instant createdAt, Instant expiresAt) {}
    public record Item(long dishId, String name, long priceFen, int quantity) {}
    public record Event(String state, String actor, Instant at, String reason) {}
    public record Payment(long orderId, String paymentNo, String kind, long amountFen, Instant succeededAt) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Detail(@JsonUnwrapped Brief brief, Checkout.Shipping shipping, String note,
                         Instant paidAt, List<Item> items, List<Event> events, List<Payment> payments,
                         FulfillmentService.Delivery delivery, Instant completedAt, String rejectReason) {}
    public record Placed(boolean created, Detail order) {}
    private record Existing(long id, byte[] hash) {}
    private record AddressedOrder(Brief brief, Checkout.Shipping shipping, String note, Instant paidAt) {}

    public static final RowMapper<Brief> BRIEF = (rs, row) -> new Brief(
            rs.getLong("id"), rs.getString("order_no"), rs.getLong("store_id"), rs.getString("store_name"),
            State.valueOf(rs.getString("state")), rs.getLong("subtotal_fen"), rs.getLong("delivery_fee_fen"),
            rs.getLong("total_fen"), rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("expires_at").toInstant());

    private final JdbcClient db;
    private final CatalogService catalog;
    private final ObjectMapper json;
    private final io.github.gzj2006.waimai.admin.ActivityService activities;

    public OrderService(JdbcClient db, CatalogService catalog, ObjectMapper json, io.github.gzj2006.waimai.admin.ActivityService activities) {
        this.db = db;
        this.catalog = catalog;
        this.json = json;
        this.activities = activities;
    }

    private byte[] digest(Checkout input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(input));
        } catch (NoSuchAlgorithmException | JsonProcessingException failure) {
            throw new IllegalStateException(failure);
        }
    }

    @Transactional
    public Placed place(long user, String key, Checkout input) {
        // Serialize checkouts for this customer before reading the key or consuming cart rows.
        db.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(user).query(Long.class).single();
        byte[] hash = digest(input);
        var previous = db.sql("SELECT id, request_hash FROM orders WHERE user_id = ? AND request_key = ?")
                .params(user, key).query((rs, i) -> new Existing(rs.getLong(1), rs.getBytes(2))).optional();
        if (previous.isPresent()) {
            if (!Arrays.equals(previous.get().hash(), hash)) {
                throw conflict("KEY_REUSED", "该结算标识已用于其他订单");
            }
            return new Placed(false, detail(user, previous.get().id()));
        }
        var store = catalog.readStoreForCartWrite(input.storeId());
        if (!store.isOpen()) throw conflict("STORE_CLOSED", "门店已休息");
        if (store.deliveryFeeFen() != input.deliveryFeeFen()) throw changed();

        var lines = input.items().stream().sorted(Comparator.comparingLong(Checkout.Line::dishId)).toList();
        if (lines.stream().map(Checkout.Line::dishId).distinct().count() != lines.size()) {
            throw ApiException.badRequest("请勿重复提交同一道菜");
        }
        List<Item> items = new ArrayList<>();
        long subtotal = 0;
        for (var line : lines) {
            Item item = reserve(user, store.id(), line);
            items.add(item);
            subtotal = Math.addExact(subtotal, Math.multiplyExact(item.priceFen(), item.quantity()));
        }
        if (subtotal < store.minOrderFen()) throw conflict("BELOW_MINIMUM", "餐费未达到起送价");

        var shipping = input.shipping();
        var keys = new GeneratedKeyHolder();
        db.sql("""
                INSERT INTO orders (order_no, user_id, store_id, store_name, request_key, request_hash,
                                    state, subtotal_fen, delivery_fee_fen, recipient, phone, address, note)
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING_PAYMENT', ?, ?, ?, ?, ?, ?)
                """).params(UUID.randomUUID().toString(), user, store.id(), store.name(), key, hash,
                        subtotal, store.deliveryFeeFen(), shipping.recipient(), shipping.phone(), shipping.address(),
                        Objects.requireNonNullElse(input.note(), "")).update(keys, "id");
        long id = keys.getKey().longValue();
        for (Item item : items) {
            db.sql("INSERT INTO order_items (order_id, dish_id, name, price_fen, quantity) VALUES (?, ?, ?, ?, ?)")
                    .params(id, item.dishId(), item.name(), item.priceFen(), item.quantity()).update();
        }
        event(id, State.PENDING_PAYMENT);
        return new Placed(true, detail(user, id));
    }

    private ApiException changed() {
        return conflict("CHECKOUT_CHANGED", "购物车、菜价或配送费已变化，请刷新后重新确认");
    }

    private Item reserve(long user, long store, Checkout.Line line) {
        // Same lock order as cart updates. A failed check rolls back all earlier reservations.
        Item item = db.sql("""
                SELECT name, price_fen FROM dishes
                WHERE id = ? AND store_id = ? AND status = 'ON_SALE' AND deleted_at IS NULL AND stock >= ?
                FOR UPDATE
                """).params(line.dishId(), store, line.quantity())
                .query((rs, i) -> new Item(line.dishId(), rs.getString(1), rs.getLong(2), line.quantity()))
                .optional().orElseThrow(() -> conflict("ITEM_UNAVAILABLE", "菜品已下架、门店不符或库存不足"));
        if (item.priceFen() != line.priceFen()) throw changed();
        int taken = db.sql("DELETE FROM cart_items WHERE user_id = ? AND store_id = ? AND dish_id = ? AND quantity = ?")
                .params(user, store, line.dishId(), line.quantity()).update();
        if (taken != 1) throw changed();
        db.sql("UPDATE dishes SET stock = stock - ?, version = version + 1 WHERE id = ?")
                .params(item.quantity(), item.dishId()).update();
        return item;
    }

    private void event(long id, State state) {
        db.sql("INSERT INTO order_events (order_id, state, actor) VALUES (?, ?, 'CUSTOMER')")
                .params(id, state.name()).update();
    }

    public Page<Brief> list(long user, State state, long page, int size) {
        if (page < 1 || size < 1 || size > 100 || page - 1 > Long.MAX_VALUE / size) {
            throw ApiException.badRequest("请检查页码和每页条数");
        }
        String where = " FROM orders WHERE user_id = ?" + (state == null ? "" : " AND state = ?");
        List<Object> args = new ArrayList<>();
        args.add(user);
        if (state != null) args.add(state.name());
        long total = db.sql("SELECT COUNT(*)" + where).params(args).query(Long.class).single();
        args.add(size);
        args.add((page - 1) * size);
        var rows = db.sql("SELECT *" + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?")
                .params(args).query(BRIEF).list();
        return new Page<>(rows, total, page, size);
    }

    private AddressedOrder find(long user, long id, boolean lock) {
        if (id < 1) throw ApiException.badRequest("订单编号须大于 0");
        return db.sql("SELECT * FROM orders WHERE user_id = ? AND id = ?" + (lock ? " FOR UPDATE" : ""))
                .params(user, id).query((rs, i) -> {
                    var paid = rs.getTimestamp("paid_at");
                    return new AddressedOrder(BRIEF.mapRow(rs, i), new Checkout.Shipping(rs.getString("recipient"),
                            rs.getString("phone"), rs.getString("address")), rs.getString("note"),
                            paid == null ? null : paid.toInstant());
                }).optional().orElseThrow(() -> ApiException.notFound("找不到该订单"));
    }

    private List<Item> items(long id) {
        return db.sql("SELECT dish_id, name, price_fen, quantity FROM order_items WHERE order_id = ? ORDER BY dish_id")
                .param(id).query(Item.class).list();
    }

    private List<Payment> payments(long id) {
        return db.sql("SELECT * FROM payments WHERE order_id = ? ORDER BY succeeded_at").param(id)
                .query((rs, i) -> new Payment(id, rs.getString("payment_no"), rs.getString("kind"),
                        rs.getLong("amount_fen"), rs.getTimestamp("succeeded_at").toInstant())).list();
    }

    public Detail detail(long user, long id) {
        var order = find(user, id, false);
        var events = db.sql("SELECT * FROM order_events WHERE order_id = ? ORDER BY id").param(id)
                .query((rs, i) -> new Event(rs.getString("state"), rs.getString("actor"),
                        rs.getTimestamp("occurred_at").toInstant(), rs.getString("reason"))).list();
        return db.sql("SELECT courier_name,courier_phone,completed_at,reject_reason FROM orders WHERE id=?").param(id)
                .query((r,n) -> new Detail(order.brief(), order.shipping(), order.note(), order.paidAt(), items(id), events, payments(id),
                        r.getString(1)==null ? null : new FulfillmentService.Delivery(r.getString(1),r.getString(2)),
                        r.getTimestamp(3)==null ? null : r.getTimestamp(3).toInstant(),r.getString(4))).single();
    }

    @Transactional
    public Payment pay(long user, long id) {
        var order = find(user, id, true);
        if (order.paidAt() != null) {
            return payments(id).stream().filter(p -> p.kind().equals("PAY")).findFirst().orElseThrow();
        }
        int paid = db.sql("""
                UPDATE orders SET state = 'PAID', paid_at = CURRENT_TIMESTAMP(6)
                WHERE id = ? AND state = 'PENDING_PAYMENT' AND expires_at > CURRENT_TIMESTAMP(6)
                """).param(id).update();
        if (paid != 1) throw conflict("NOT_PAYABLE", "订单已过期或不可付款");
        db.sql("""
                INSERT INTO payments (order_id, payment_no, kind, amount_fen, succeeded_at)
                SELECT id, ?, 'PAY', total_fen, paid_at FROM orders WHERE id = ?
                """).params(UUID.randomUUID().toString(), id).update();
        event(id, State.PAID);
        activities.purchase(id);
        return payments(id).get(0);
    }

    @Transactional
    public Detail cancel(long user, long id) {
        State state = find(user, id, true).brief().state();
        if (state == State.CANCELLED) return detail(user, id);
        if (state != State.PENDING_PAYMENT) throw conflict("NOT_CANCELLABLE", "仅待付款订单可以取消");
        db.sql("UPDATE orders SET state = 'CANCELLED' WHERE id = ?").param(id).update();
        restock(id);
        event(id, State.CANCELLED);
        return detail(user, id);
    }

    // Caller holds the order lock and changes its state in the same transaction.
    public void restock(long id) {
        for (Item item : items(id)) {
            db.sql("UPDATE dishes SET stock = stock + ?, version = version + 1 WHERE id = ?")
                    .params(item.quantity(), item.dishId()).update();
        }
    }
}
