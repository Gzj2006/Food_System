package io.github.gzj2006.waimai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static java.nio.charset.StandardCharsets.UTF_8;

public abstract class FeatureTestSupport {
    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcClient db;
    @Autowired protected ObjectMapper json;
    protected String token(String role, Long store) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        db.sql("INSERT INTO users(email,password_hash,role,store_id) VALUES (?,?,?,?)")
                .params(email, Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8().encode("ExamplePass-123"), role, store).update();
        return value(call(post("/api/v1/auth/login"), null, Map.of("email", email, "password", "ExamplePass-123"))
                .andExpect(status().isOk())).path("accessToken").asText();
    }
    protected ResultActions call(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(APPLICATION_JSON).content(body instanceof String ? (String) body : json.writeValueAsString(body));
        return mvc.perform(request);
    }
    protected JsonNode value(ResultActions response) throws Exception { return json.readTree(response.andReturn().getResponse().getContentAsString(UTF_8)); }
    protected String checkout() { return """
            {"storeId":7,"items":[{"dishId":42,"quantity":2,"priceFen":1800}],"deliveryFeeFen":200,
             "shipping":{"recipient":"测试顾客","phone":"13800000000","address":"东门取餐点"}}
            """; }
    protected long order(String customer, boolean paid) throws Exception {
        call(put("/api/v1/carts/7/items/42"), customer, Map.of("quantity", 2)).andExpect(status().isOk());
        long id = value(call(post("/api/v1/orders").header("Idempotency-Key", UUID.randomUUID().toString()), customer, checkout())
                .andExpect(status().isCreated())).path("id").asLong();
        if (paid) call(post("/api/v1/orders/" + id + "/pay"), customer, null).andExpect(status().isOk());
        return id;
    }
}
