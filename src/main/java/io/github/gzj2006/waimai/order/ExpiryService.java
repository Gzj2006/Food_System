package io.github.gzj2006.waimai.order;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExpiryService {
    private final JdbcClient db;
    private final OrderService orders;
    public ExpiryService(JdbcClient db, OrderService orders) { this.db=db; this.orders=orders; }
    @Transactional
    public boolean closeOne(long id) {
        var due=db.sql("SELECT id FROM orders WHERE id=? AND state='PENDING_PAYMENT' AND expires_at<=NOW(6) FOR UPDATE")
                .param(id).query(Long.class).optional();
        if (due.isEmpty()) return false;
        db.sql("UPDATE orders SET state='CANCELLED' WHERE id=?").param(id).update();
        orders.restock(id);
        db.sql("INSERT INTO order_events(order_id,state,actor,reason) VALUES (?,'CANCELLED','SYSTEM','超过付款时限，自动关闭')").param(id).update();
        return true;
    }
}
