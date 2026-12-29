package io.github.gzj2006.waimai.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrderApiTest {
    private static final String ORDERS = "/api/v1/orders";
    private static final String BODY = """
            {"storeId":7,"items":[{"dishId":42,"quantity":2,"priceFen":1800}],"deliveryFeeFen":200,
             "shipping":{"recipient":"顾客甲","phone":"13800000000","address":"东门取餐点"},"note":"少辣"}
            """;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient db;
    private String token;
    private String email;

    private String customer() throws Exception {
        email = UUID.randomUUID() + "@example.test";
        String credentials = json.writeValueAsString(Map.of("email", email,
                "password", "DemoPassword-4"));
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(credentials))
                .andExpect(status().isCreated());
        return "Bearer " + body(mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                .content(credentials)).andExpect(status().isOk())).path("accessToken").asText();
    }

    void prepare() throws Exception {
        token = customer();
        for (long dish : new long[]{42, 43, 51}) {
            mvc.perform(put("/api/v1/carts/" + (dish == 51 ? 8 : 7) + "/items/" + dish)
                    .header("Authorization", token).contentType(APPLICATION_JSON).content("""
                            {"quantity":2}
                            """)).andExpect(status().isOk());
        }
    }

    private JsonNode body(ResultActions response) throws Exception {
        return json.readTree(response.andReturn().getResponse().getContentAsString(UTF_8));
    }

    private ResultActions place(String data) throws Exception {
        return mvc.perform(post(ORDERS).header("Authorization", token).header("Idempotency-Key", "checkout-001")
                .contentType(APPLICATION_JSON).content(data));
    }

    private int stock() {
        return db.sql("SELECT stock FROM dishes WHERE id = 42").query(Integer.class).single();
    }

    @Test
    void pricesOnceAndPreservesHistoryAndUnselectedItems() throws Exception {
        prepare();
        int before = stock();
        var order = body(place(BODY).andExpect(status().isCreated()).andExpect(jsonPath("$.totalFen").value(3800))
                .andExpect(jsonPath("$.state").value("PENDING_PAYMENT")));
        long id = order.get("id").asLong();
        place(BODY).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        place(BODY.replace("少辣", "微辣")).andExpect(status().isConflict());
        assertEquals(before - 2, stock());
        for (int store : new int[]{7, 8}) {
            mvc.perform(get("/api/v1/carts/" + store).header("Authorization", token))
                    .andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].dishId").value(store == 7 ? 43 : 51));
        }
        db.sql("UPDATE dishes SET price_fen = 2500, name = '新菜名' WHERE id = 42").update();
        String path = ORDERS + "/" + id;
        var payment = body(mvc.perform(post(path + "/pay").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amountFen").value(3800)));
        assertEquals(payment, body(mvc.perform(post(path + "/pay").header("Authorization", token))));
        mvc.perform(post(path + "/cancel").header("Authorization", token)).andExpect(status().isConflict());
        mvc.perform(get(path).header("Authorization", token)).andExpect(jsonPath("$.items[0].name").value("鸡腿饭"))
                .andExpect(jsonPath("$.items[0].priceFen").value(1800)).andExpect(jsonPath("$.events.length()").value(2))
                .andExpect(jsonPath("$.payments.length()").value(1)).andExpect(jsonPath("$.state").value("PAID"));
        mvc.perform(get(ORDERS + "?state=PAID&size=1").header("Authorization", token))
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].shipping").doesNotExist());
        assertEquals(before - 2, stock());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rejectsInvalidCheckoutWithoutConsumingFirstItem() throws Exception {
        // Give each HTTP request its own transaction so the assertions see committed stock.
        try {
            prepare();
            checkRollback();
        } finally {
            db.sql("DELETE FROM users WHERE email = ?").param(email).update();
        }
    }

    private void checkRollback() throws Exception {
        int before = stock();
        place(BODY.replace("1800", "1")).andExpect(status().isConflict());
        place(BODY.replace("200,", "0,")).andExpect(status().isConflict());
        place(BODY.replace(":2,", ":1,")).andExpect(status().isConflict());
        place(BODY.replace(":2,", ":2.5,")).andExpect(status().isBadRequest());
        var two = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(BODY);
        var second = two.withArray("items").addObject().put("dishId", 42).put("quantity", 2).put("priceFen", 1800);
        place(two.toString()).andExpect(status().isBadRequest());
        second.put("dishId", 43).put("quantity", 99).put("priceFen", 2200);
        place(two.toString()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ITEM_UNAVAILABLE"));
        assertEquals(before, stock());
        mvc.perform(get("/api/v1/carts/7").header("Authorization", token)).andExpect(jsonPath("$.items.length()").value(2));
        mvc.perform(get(ORDERS).header("Authorization", token)).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void rejectsOtherCustomersAndLatePaymentAndRestocksOnlyOnce() throws Exception {
        prepare();
        int before = stock();
        long id = body(place(BODY).andExpect(status().isCreated())).get("id").asLong();
        String path = ORDERS + "/" + id;
        String other = customer();
        mvc.perform(get(path).header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(post(path + "/pay").header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(post(path + "/cancel").header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(get(ORDERS).header("Authorization", other)).andExpect(jsonPath("$.total").value(0));
        db.sql("UPDATE orders SET expires_at = NOW() - INTERVAL 1 MINUTE WHERE id = ?").param(id).update();
        mvc.perform(post(path + "/pay").header("Authorization", token)).andExpect(status().isConflict());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(path + "/cancel").header("Authorization", token))
                    .andExpect(jsonPath("$.state").value("CANCELLED")).andExpect(jsonPath("$.events.length()").value(2));
        }
        assertEquals(before, stock());
    }
}
