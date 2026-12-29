package io.github.gzj2006.waimai.merchant;

import io.github.gzj2006.waimai.FeatureTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MenuApiTest extends FeatureTestSupport {
    @Test void enforcesRoleStoreAndVersionsAndRetainsSoftDeletedHistory() throws Exception {
        String merchant = token("MERCHANT", 7L), other = token("MERCHANT", 8L), customer = token("CUSTOMER", null);
        call(get("/api/v1/merchant/store"), null, null).andExpect(status().isUnauthorized());
        call(get("/api/v1/merchant/store"), customer, null).andExpect(status().isForbidden());
        call(get("/api/v1/merchant/store"), merchant, null).andExpect(jsonPath("$.id").value(7));
        call(patch("/api/v1/merchant/store"), merchant, Map.of("version", 0, "isOpen", false))
                .andExpect(jsonPath("$.isOpen").value(false)).andExpect(jsonPath("$.version").value(1));
        call(patch("/api/v1/merchant/store"), merchant, Map.of("version", 0, "name", "旧页面")).andExpect(status().isConflict());
        var dish = value(call(post("/api/v1/merchant/dishes"), merchant,
                Map.of("name", "测试饭", "category", "测试", "priceFen", 1500, "stock", 8, "status", "OFF_SALE"))
                .andExpect(status().isCreated()));
        long id = dish.path("id").asLong();
        call(patch("/api/v1/merchant/dishes/" + id), other, Map.of("version", 0, "stock", 4)).andExpect(status().isNotFound());
        call(patch("/api/v1/merchant/dishes/" + id), merchant, Map.of("version", 0, "status", "ON_SALE"))
                .andExpect(jsonPath("$.version").value(1));
        call(delete("/api/v1/merchant/dishes/" + id), merchant, null).andExpect(status().isNoContent());
        call(get("/api/v1/dishes/" + id), null, null).andExpect(status().isNotFound());
        call(post("/api/v1/merchant/dishes"), merchant, Map.of("name", "非法", "priceFen", -1)).andExpect(status().isBadRequest());
    }
}
