package io.github.gzj2006.waimai.order;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.LoggerFactory;

@Component
@ConditionalOnProperty(name="waimai.jobs.enabled",havingValue="true",matchIfMissing=true)
public class ExpiryWorker {
    private final JdbcClient db;
    private final ExpiryService expiry;
    public ExpiryWorker(JdbcClient db, ExpiryService expiry) { this.db=db; this.expiry=expiry; }
    @Scheduled(fixedDelayString="${waimai.jobs.interval-ms:60000}",initialDelayString="${waimai.jobs.initial-delay-ms:60000}")
    public void closeDue() {
        for(long id:db.sql("SELECT id FROM orders WHERE state='PENDING_PAYMENT' AND expires_at<=NOW(6) ORDER BY id LIMIT 100").query(Long.class).list()) {
            try { expiry.closeOne(id); }
            catch (RuntimeException e) { LoggerFactory.getLogger(getClass()).warn("超时订单 {} 本轮处理失败，将于下轮重试",id); }
        }
        db.sql("DELETE FROM sessions WHERE expires_at<=NOW(6)").update();
    }
}
