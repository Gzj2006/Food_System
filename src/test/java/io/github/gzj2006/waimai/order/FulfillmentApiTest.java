package io.github.gzj2006.waimai.order;

import io.github.gzj2006.waimai.FeatureTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FulfillmentApiTest extends FeatureTestSupport {
    @Test void completesDeliveryOnlyThroughCorrectRoleAndStateAndDeduplicatesMail() throws Exception {
        String customer=token("CUSTOMER",null), merchant=token("MERCHANT",7L), other=token("MERCHANT",8L);
        long id=order(customer,true);
        String own="/api/v1/orders/"+id, path="/api/v1/merchant/orders/"+id;
        call(get(path),other,null).andExpect(status().isNotFound());
        call(post(path+"/accept"),customer,null).andExpect(status().isForbidden());
        call(post(own+"/confirm"),customer,null).andExpect(status().isConflict());
        call(post(path+"/deliver"),merchant,null).andExpect(status().isConflict());
        for(int i=0;i<2;i++) call(post(path+"/accept"),merchant,null).andExpect(jsonPath("$.state").value("PREPARING"));
        var delivery=Map.of("courierName","测试配送员","courierPhone","13800000000");
        for(int i=0;i<2;i++) call(post(path+"/dispatch"),merchant,delivery).andExpect(jsonPath("$.delivery.courierName").value("测试配送员"));
        call(post(path+"/dispatch"),merchant,Map.of("courierName","其他人","courierPhone","13800000000")).andExpect(status().isConflict());
        call(post(path+"/deliver"),merchant,null).andExpect(jsonPath("$.state").value("DELIVERED"));
        for(int i=0;i<2;i++) call(post(own+"/confirm"),customer,null).andExpect(jsonPath("$.state").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").exists()).andExpect(jsonPath("$.events.length()").value(6));
        assertEquals(2,db.sql("SELECT COUNT(*) FROM mail_tasks WHERE order_id=?").param(id).query(Integer.class).single());
    }

    @Test void refundsOriginalAmountAndRestocksOnce() throws Exception {
        String c=token("CUSTOMER",null), m=token("MERCHANT",7L);
        int stock=db.sql("SELECT stock FROM dishes WHERE id=42").query(Integer.class).single();
        long id=order(c,true);
        for(int i=0;i<2;i++) call(post("/api/v1/merchant/orders/"+id+"/reject"),m,Map.of("reason","食材不足"))
                .andExpect(jsonPath("$.state").value("REFUNDED")).andExpect(jsonPath("$.payments.length()").value(2));
        assertEquals(stock,db.sql("SELECT stock FROM dishes WHERE id=42").query(Integer.class).single());
        assertEquals(3800,db.sql("SELECT amount_fen FROM payments WHERE order_id=? AND kind='REFUND'").param(id).query(Integer.class).single());
        assertEquals(1,db.sql("SELECT COUNT(*) FROM mail_tasks WHERE order_id=?").param(id).query(Integer.class).single());
        call(post("/api/v1/merchant/orders/"+id+"/accept"),m,null).andExpect(status().isConflict());
    }
}
