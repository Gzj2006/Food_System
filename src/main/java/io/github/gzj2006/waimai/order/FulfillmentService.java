package io.github.gzj2006.waimai.order;

import io.github.gzj2006.waimai.notification.MailQueue;
import io.github.gzj2006.waimai.catalog.Page;
import io.github.gzj2006.waimai.web.*;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static io.github.gzj2006.waimai.order.OrderService.State.*;

@Service
@Transactional(readOnly = true)
public class FulfillmentService {
    public record Delivery(@NotBlank @Size(max=40) String courierName,
                           @NotBlank @Pattern(regexp="[0-9+() -]{6,24}") String courierPhone) {}
    public record Reject(@NotBlank @Size(max=200) String reason) {}
    private final JdbcClient db;
    private final OrderService orders;
    private final MailQueue mail;
    public FulfillmentService(JdbcClient db, OrderService orders, MailQueue mail) { this.db=db; this.orders=orders; this.mail=mail; }

    public Page<OrderService.Brief> list(long store, String orderNo, OrderService.State state, long page, int size) {
        String where = "FROM orders WHERE store_id = ?";
        List<Object> args = new ArrayList<>(List.of(store));
        if (orderNo != null && !orderNo.isBlank()) {
            if (orderNo.length()>40) throw ApiException.badRequest("订单号过长");
            where += " AND order_no = ?"; args.add(orderNo);
        }
        if (state != null) { where += " AND state = ?"; args.add(state.name()); }
        return Queries.page(db, where, args, "created_at DESC,id DESC", OrderService.BRIEF, page, size);
    }
    private long owner(long store, long id, boolean lock) {
        if (id < 1) throw ApiException.badRequest("订单编号须大于 0");
        return db.sql("SELECT user_id FROM orders WHERE store_id=? AND id=?" + (lock ? " FOR UPDATE" : ""))
                .params(store,id).query(Long.class).optional().orElseThrow(() -> ApiException.notFound("找不到本店订单"));
    }
    public OrderService.Detail detail(long store, long id) { return orders.detail(owner(store,id,false),id); }

    @Transactional
    public OrderService.Detail advance(long store, long id, String action, Delivery delivery, Reject reject) {
        long user = owner(store,id,true);
        var current = orders.detail(user,id);
        var state = current.brief().state();
        var target = switch (action) {
            case "accept" -> PREPARING;
            case "dispatch" -> DELIVERING;
            case "deliver" -> DELIVERED;
            case "reject" -> REFUNDED;
            default -> throw ApiException.badRequest("不支持的订单操作");
        };
        if (state == target) {
            if (delivery != null && !delivery.equals(current.delivery())
                    || reject != null && !reject.reason().equals(current.rejectReason()))
                throw ApiException.conflict("STATE_CONFLICT","重试的配送信息或拒单原因与原记录不同");
            return current;
        }
        var source = switch (action) { case "accept", "reject" -> PAID; case "dispatch" -> PREPARING; default -> DELIVERING; };
        if (state != source) throw ApiException.conflict("STATE_CONFLICT","当前订单状态不允许此操作");
        switch (action) {
            case "dispatch" -> db.sql("UPDATE orders SET courier_name=?,courier_phone=? WHERE id=?")
                    .params(delivery.courierName(),delivery.courierPhone(),id).update();
            case "deliver" -> db.sql("UPDATE orders SET delivered_at=NOW(6) WHERE id=?").param(id).update();
            case "reject" -> {
                db.sql("UPDATE orders SET reject_reason=? WHERE id=?").params(reject.reason(),id).update();
                db.sql("INSERT INTO payments(order_id,payment_no,kind,amount_fen,succeeded_at) SELECT id,?,'REFUND',total_fen,NOW(6) FROM orders WHERE id=?")
                        .params(UUID.randomUUID().toString(),id).update();
                orders.restock(id);
            }
            default -> {}
        }
        db.sql("UPDATE orders SET state=? WHERE id=?").params(target.name(),id).update();
        db.sql("INSERT INTO order_events(order_id,state,actor,reason) VALUES (?,?,'MERCHANT',?)")
                .params(id,target.name(),reject == null ? null : reject.reason()).update();
        if (target == DELIVERING || target == REFUNDED) mail.enqueue(id,target.name());
        return orders.detail(user,id);
    }

    @Transactional
    public OrderService.Detail confirm(long user, long id) {
        var row = db.sql("SELECT state FROM orders WHERE user_id=? AND id=? FOR UPDATE").params(user,id)
                .query(String.class).optional().orElseThrow(() -> ApiException.notFound("找不到该订单"));
        if (row.equals("COMPLETED")) return orders.detail(user,id);
        if (!row.equals("DELIVERED")) throw ApiException.conflict("STATE_CONFLICT","请等待商家登记送达后再确认收餐");
        db.sql("UPDATE orders SET state='COMPLETED', completed_at=NOW(6) WHERE id=?").param(id).update();
        db.sql("INSERT INTO order_events(order_id,state,actor) VALUES (?,'COMPLETED','CUSTOMER')").param(id).update();
        mail.enqueue(id,"COMPLETED");
        return orders.detail(user,id);
    }
}
