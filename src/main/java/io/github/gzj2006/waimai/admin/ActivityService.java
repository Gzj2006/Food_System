package io.github.gzj2006.waimai.admin;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class ActivityService {
    private final JdbcClient db;
    public ActivityService(JdbcClient db) { this.db=db; }
    @Transactional public void view(long user,long dish) {
        db.sql("INSERT INTO activities(customer_id,type,dish_id) VALUES (?,'VIEW',?)").params(user,dish).update();
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void purchase(long order) {
        db.sql("""
                INSERT INTO activities(customer_id,type,dish_id,order_id,quantity)
                SELECT o.user_id,'PURCHASE',i.dish_id,o.id,i.quantity
                FROM orders o JOIN order_items i ON i.order_id=o.id WHERE o.id=?
                """).param(order).update();
    }
}
