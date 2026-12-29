package io.github.gzj2006.waimai.notification;

import io.github.gzj2006.waimai.FeatureTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties={"waimai.mail.mode=smtp","waimai.mail.initial-delay-ms=3600000"})
@AutoConfigureMockMvc
@Transactional
class MailWorkerTest extends FeatureTestSupport {
    @Autowired MailWorker worker;
    @Autowired MailQueue queue;
    @MockitoBean MailGateway gateway;

    @Test void retriesFailureAndRecordsSentOnlyAfterSuccess() throws Exception {
        String c=token("CUSTOMER",null);
        long id=order(c,true);
        queue.enqueue(id,"DELIVERING");
        queue.enqueue(id,"DELIVERING");
        doThrow(new IllegalStateException("local SMTP unavailable")).doNothing().when(gateway)
                .send(eq(id),anyString(),anyString(),eq("DELIVERING"));
        worker.sendDue();
        assertEquals("PENDING", db.sql("SELECT state FROM mail_tasks WHERE order_id=?").param(id).query(String.class).single());
        assertEquals(1,db.sql("SELECT attempts FROM mail_tasks WHERE order_id=?").param(id).query(Integer.class).single());
        db.sql("UPDATE mail_tasks SET next_attempt_at=NOW(6)-INTERVAL 1 SECOND WHERE order_id=?").param(id).update();
        worker.sendDue();
        worker.sendDue();
        assertEquals("SENT", db.sql("SELECT state FROM mail_tasks WHERE order_id=?").param(id).query(String.class).single());
        verify(gateway,times(2)).send(eq(id),anyString(),anyString(),eq("DELIVERING"));
    }
}
