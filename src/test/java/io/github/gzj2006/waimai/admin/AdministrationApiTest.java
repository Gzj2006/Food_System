package io.github.gzj2006.waimai.admin;

import io.github.gzj2006.waimai.FeatureTestSupport;
import io.github.gzj2006.waimai.order.ExpiryService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdministrationApiTest extends FeatureTestSupport {
    @Autowired ExpiryService expiry;

    @Test void recordsViewsAndPurchaseOnceAndRevokesAllCustomerSessions() throws Exception {
        String c=token("CUSTOMER",null),a=token("ADMIN",null),m=token("MERCHANT",7L);
        long user=value(call(get("/api/v1/auth/me"),c,null)).path("id").asLong();
        call(get("/api/v1/dishes/42"),c,null).andExpect(status().isOk());
        long order=order(c,true);
        call(post("/api/v1/orders/"+order+"/pay"),c,null).andExpect(status().isOk());
        String path="/api/v1/admin/customers/"+user;
        call(get(path+"/activities"),m,null).andExpect(status().isForbidden());
        call(get(path+"/activities"),a,null).andExpect(jsonPath("$.total").value(2));
        call(get(path+"/activities?type=PURCHASE"),a,null).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2));
        call(patch(path),a,Map.of("enabled",false)).andExpect(jsonPath("$.enabled").value(false));
        call(get("/api/v1/auth/me"),c,null).andExpect(status().isUnauthorized());
        call(get("/api/v1/admin/customers?enabled=false"),a,null).andExpect(jsonPath("$.total").value(1));
        call(patch(path),a,Map.of("enabled",true)).andExpect(jsonPath("$.enabled").value(true));
        call(get("/api/v1/auth/me"),c,null).andExpect(status().isUnauthorized());
        call(get("/api/v1/admin/customers?page=0"),a,null).andExpect(status().isBadRequest());
    }

    @Test void expiresOnlyUnpaidOrdersAndRestoresStockOnce() throws Exception {
        String c=token("CUSTOMER",null);
        int before=db.sql("SELECT stock FROM dishes WHERE id=42").query(Integer.class).single();
        long id=order(c,false);
        assertFalse(expiry.closeOne(id));
        db.sql("UPDATE orders SET expires_at=NOW()-INTERVAL 1 MINUTE WHERE id=?").param(id).update();
        assertTrue(expiry.closeOne(id));assertFalse(expiry.closeOne(id));
        assertEquals(before,db.sql("SELECT stock FROM dishes WHERE id=42").query(Integer.class).single());
        call(post("/api/v1/orders/"+id+"/pay"),c,null).andExpect(status().isConflict());
        call(get("/api/v1/orders/"+id),c,null).andExpect(jsonPath("$.state").value("CANCELLED"));
        long paid=order(c,true);
        db.sql("UPDATE orders SET expires_at=NOW()-INTERVAL 1 MINUTE WHERE id=?").param(paid).update();
        assertFalse(expiry.closeOne(paid));
    }

    @Test void countsCompletedOrdersInShanghaiDayWithoutRepeatingDeliveryFees() throws Exception {
        String c=token("CUSTOMER",null),a=token("ADMIN",null),m=token("MERCHANT",7L),other=token("MERCHANT",8L);
        long id=order(c,true);
        db.sql("INSERT INTO order_items(order_id,dish_id,name,price_fen,quantity) VALUES (?,43,'附加饭',2200,1)").param(id).update();
        db.sql("UPDATE orders SET subtotal_fen=5800,state='COMPLETED',completed_at='2026-12-29 16:00:00' WHERE id=?").param(id).update();
        long excluded=order(c,true);
        db.sql("UPDATE orders SET state='REFUNDED',completed_at='2026-12-29 16:00:00' WHERE id=?").param(excluded).update();
        String query="?from=2026-12-29&to=2026-12-31";
        call(get("/api/v1/admin/reports/sales"+query),a,null).andExpect(jsonPath("$.totals.orderCount").value(1))
                .andExpect(jsonPath("$.totals.portions").value(3)).andExpect(jsonPath("$.totals.deliveryFeeFen").value(200))
                .andExpect(jsonPath("$.totals.totalFen").value(6000)).andExpect(jsonPath("$.daily.length()").value(2))
                .andExpect(jsonPath("$.daily[0].orderCount").value(0)).andExpect(jsonPath("$.daily[1].orderCount").value(1))
                .andExpect(jsonPath("$.byDish.length()").value(2));
        call(get("/api/v1/merchant/reports/sales"+query),other,null).andExpect(jsonPath("$.totals.totalFen").value(0));
        call(get("/api/v1/merchant/reports/sales"+query),m,null).andExpect(jsonPath("$.totals.totalFen").value(6000));
        call(get("/api/v1/admin/reports/sales?from=2026-12-29&to=2026-12-29"),a,null).andExpect(status().isBadRequest());
        call(get("/api/v1/admin/reports/sales"+query),c,null).andExpect(status().isForbidden());
    }

    @Test void exposesNotificationQueueToAdminOnly() throws Exception {
        String c=token("CUSTOMER",null),a=token("ADMIN",null);
        long id=order(c,true);
        db.sql("INSERT INTO mail_tasks(order_id,event,recipient,state) VALUES (?,'COMPLETED','test@example.test','FAILED')").param(id).update();
        long task=db.sql("SELECT id FROM mail_tasks WHERE order_id=?").param(id).query(Long.class).single();
        call(get("/api/v1/admin/mail-tasks"),c,null).andExpect(status().isForbidden());
        call(get("/api/v1/admin/mail-tasks"),a,null).andExpect(jsonPath("$.mode").value("preview"));
        call(post("/api/v1/admin/mail-tasks/"+task+"/retry"),a,null).andExpect(jsonPath("$.state").value("PENDING"));
        call(post("/api/v1/admin/mail-tasks/"+task+"/retry"),a,null).andExpect(status().isConflict());
    }
}
