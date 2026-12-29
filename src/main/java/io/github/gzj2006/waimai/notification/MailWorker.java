package io.github.gzj2006.waimai.notification;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
@ConditionalOnProperty(name = "waimai.mail.mode", havingValue = "smtp")
public class MailWorker {
    private static final Logger LOG = LoggerFactory.getLogger(MailWorker.class);
    private final JdbcClient db;
    private final MailGateway gateway;
    private final TransactionTemplate tx;
    private record Task(long id, long order, String orderNo, String recipient, String event) {}
    public MailWorker(JdbcClient db, MailGateway gateway, TransactionTemplate tx) {
        this.db = db; this.gateway = gateway; this.tx = tx;
    }
    @Scheduled(fixedDelayString = "${waimai.mail.interval-ms:10000}", initialDelayString = "${waimai.mail.initial-delay-ms:10000}")
    public void sendDue() {
        for (int i = 0; i < 10; i++) {
            String lease = UUID.randomUUID().toString();
            Task task = tx.execute(status -> {
                var due = db.sql("""
                        SELECT m.id,m.order_id,o.order_no,m.recipient,m.event FROM mail_tasks m
                        JOIN orders o ON o.id = m.order_id
                        WHERE m.state IN ('PENDING','SENDING') AND m.next_attempt_at <= CURRENT_TIMESTAMP(6)
                        AND m.attempts < 5 ORDER BY m.id LIMIT 1 FOR UPDATE SKIP LOCKED
                        """).query((r,n) -> new Task(r.getLong(1),r.getLong(2),r.getString(3),r.getString(4),r.getString(5))).optional();
                if (due.isEmpty()) return null;
                db.sql("UPDATE mail_tasks SET state='SENDING', attempts=attempts+1, lease_token=?, next_attempt_at=NOW(6)+INTERVAL 5 MINUTE WHERE id=?")
                        .params(lease,due.get().id()).update();
                return due.get();
            });
            if (task == null) break;
            try {
                gateway.send(task.order(), task.orderNo(), task.recipient(), task.event());
                db.sql("UPDATE mail_tasks SET state='SENT',sent_at=NOW(6),lease_token=NULL WHERE id=? AND lease_token=?")
                        .params(task.id(),lease).update();
            } catch (RuntimeException failure) {
                // SMTP may contain credentials or recipient addresses in its error text.
                LOG.warn("邮件任务 {} 本次投递失败，等待重试", task.id());
                db.sql("""
                        UPDATE mail_tasks SET state=IF(attempts>=5,'FAILED','PENDING'), lease_token=NULL,
                        next_attempt_at=TIMESTAMPADD(SECOND, LEAST(3600, 30 * POW(2, attempts)), NOW(6))
                        WHERE id=? AND lease_token=?
                        """).params(task.id(),lease).update();
            }
        }
        db.sql("UPDATE mail_tasks SET state='FAILED',lease_token=NULL WHERE state='SENDING' AND attempts>=5 AND next_attempt_at<=NOW(6)").update();
    }
}
