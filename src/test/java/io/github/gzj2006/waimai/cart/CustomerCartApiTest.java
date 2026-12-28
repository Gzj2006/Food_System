package io.github.gzj2006.waimai.cart;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CustomerCartApiTest {
    private static final String CART = "/api/v1/carts";
    private static final String AUTH = "/api/v1/auth";
    private static final String PASSWORD = "ExamplePass-3";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcClient db;

    @Test
    void normalizesEmailAndRevokesOnlyTheLoggedOutSession() throws Exception {
        String email = uniqueEmail();
        register(" " + email.toUpperCase(Locale.ROOT) + " ", PASSWORD, email);
        String first = login(email);
        String second = login(email);
        assertNotEquals(first, second);
        mvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, first))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("CUSTOMER"));
        mvc.perform(post(AUTH + "/logout").header(HttpHeaders.AUTHORIZATION, first))
                .andExpect(status().isNoContent());
        mvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, first))
                .andExpect(status().isUnauthorized()).andExpect(header().string("WWW-Authenticate", "Bearer"));
        mvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, second))
                .andExpect(status().isOk());
        mvc.perform(post(AUTH + "/login").contentType(APPLICATION_JSON).content(credentials(email, "WrongPass-3")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(post(AUTH + "/register").contentType(APPLICATION_JSON).content(credentials(email, PASSWORD)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void isolatesAccountsAndStoresAndLoadsCartAfterAnotherLogin() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD, email);
        String first = login(email);
        save(first, 7, 42, 2);
        save(first, 7, 42, 2);
        save(first, 8, 51, 3);
        mvc.perform(post(AUTH + "/logout").header(HttpHeaders.AUTHORIZATION, first))
                .andExpect(status().isNoContent());
        String reLogin = login(email);
        mvc.perform(get(CART + "/7").header(HttpHeaders.AUTHORIZATION, reLogin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.subtotalFen").value(3600));
        mvc.perform(get(CART + "/8").header(HttpHeaders.AUTHORIZATION, reLogin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].dishId").value(51));

        String otherEmail = uniqueEmail();
        register(otherEmail, PASSWORD, otherEmail);
        String other = login(otherEmail);
        mvc.perform(get(CART + "/7").header(HttpHeaders.AUTHORIZATION, other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        remove(other, 7, 42);
        mvc.perform(get(CART + "/7").header(HttpHeaders.AUTHORIZATION, reLogin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].dishId").value(42));
        remove(reLogin, 7, 42);
        remove(reLogin, 7, 42);
        mvc.perform(get(CART + "/7").header(HttpHeaders.AUTHORIZATION, reLogin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void rejectsInvalidWritesAndRetainsUnavailableItemsAtCurrentPrices() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD, email);
        String token = login(email);
        mvc.perform(get(CART + "/7")).andExpect(status().isUnauthorized());
        rejectWrite(token, 7, 51, "1", "DISH_STORE_MISMATCH");
        rejectWrite(token, 7, 44, "1", "OUT_OF_STOCK");
        rejectWrite(token, 9, 61, "1", "ITEM_UNAVAILABLE");
        mvc.perform(put(CART + "/7/items/42").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content("{\"quantity\":1.5}"))
                .andExpect(status().isBadRequest());

        save(token, 7, 42, 2);
        db.sql("UPDATE dishes SET stock = 1, price_fen = 1900 WHERE id = 42").update();
        mvc.perform(get(CART + "/7").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subtotalFen").value(0))
                .andExpect(jsonPath("$.items[0].priceFen").value(1900))
                .andExpect(jsonPath("$.items[0].available").value(false));
        save(token, 7, 42, 1);
        mvc.perform(get(CART + "/7").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subtotalFen").value(1900))
                .andExpect(jsonPath("$.items[0].available").value(true));
    }

    @Test
    void ignoresExpiredSessionsAndRejectsClientSuppliedRoles() throws Exception {
        String email = uniqueEmail();
        mvc.perform(post(AUTH + "/register").contentType(APPLICATION_JSON)
                .content(credentials(email, PASSWORD).replace("}", ",\"role\":\"ADMIN\"}")))
                .andExpect(status().isBadRequest());
        register(email, PASSWORD, email);
        String token = login(email);
        db.sql("""
                UPDATE sessions SET expires_at = CURRENT_TIMESTAMP(6) - INTERVAL 1 MINUTE
                WHERE user_id = (SELECT id FROM users WHERE email = :email)
                """).param("email", email).update();
        mvc.perform(get(CART + "/7").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
    }

    private void register(String email, String password, String normalized) throws Exception {
        mvc.perform(post(AUTH + "/register").contentType(APPLICATION_JSON).content(credentials(email, password)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.email").value(normalized))
                .andExpect(jsonPath("$.storeId").doesNotExist()).andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    private String login(String email) throws Exception {
        String body = mvc.perform(post(AUTH + "/login").contentType(APPLICATION_JSON).content(credentials(email, PASSWORD)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString(UTF_8);
        JsonNode session = json.readTree(body);
        return "Bearer " + session.get("accessToken").asText();
    }

    private void save(String token, long store, long dish, int quantity) throws Exception {
        mvc.perform(put(CART + "/" + store + "/items/" + dish).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content("{\"quantity\":" + quantity + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(quantity));
    }

    private void remove(String token, long store, long dish) throws Exception {
        mvc.perform(delete(CART + "/" + store + "/items/" + dish).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());
    }

    private void rejectWrite(String token, long store, long dish, String quantity, String code) throws Exception {
        mvc.perform(put(CART + "/" + store + "/items/" + dish).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content("{\"quantity\":" + quantity + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(code));
    }

    private String credentials(String email, String password) throws Exception {
        return json.writeValueAsString(Map.of("email", email, "password", password));
    }

    private static String uniqueEmail() {
        return UUID.randomUUID() + "@example.test";
    }
}
