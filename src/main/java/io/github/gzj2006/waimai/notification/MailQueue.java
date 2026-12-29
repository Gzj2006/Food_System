package io.github.gzj2006.waimai.notification;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

@Service
public class MailQueue {
    private final JdbcClient db;
    public MailQueue(JdbcClient db) { this.db = db; }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(long order, String event) {
        db.sql("""
                INSERT IGNORE INTO mail_tasks (order_id, event, recipient)
                SELECT o.id, ?, u.email FROM orders o JOIN users u ON u.id = o.user_id WHERE o.id = ?
                """).params(event, order).update();
    }
}
