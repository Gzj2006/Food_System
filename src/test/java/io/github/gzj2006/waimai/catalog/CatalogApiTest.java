package io.github.gzj2006.waimai.catalog;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CatalogApiTest {
    @Autowired
    private MockMvc mvc;

    @Test
    void filtersAndPaginatesStores() throws Exception {
        mvc.perform(get("/api/v1/stores").param("isOpen", "true").param("page", "2").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.items[0].id").value(8))
                .andExpect(jsonPath("$.items[0].isOpen").value(true));

        mvc.perform(get("/api/v1/stores").param("q", "  巷口  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(7));
    }

    @Test
    void readsStoreAndDishWithMoneyInFen() throws Exception {
        mvc.perform(get("/api/v1/stores/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minOrderFen").value(2000))
                .andExpect(jsonPath("$.deliveryFeeFen").value(200));

        mvc.perform(get("/api/v1/dishes/42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("鸡腿饭"))
                .andExpect(jsonPath("$.priceFen").value(1800));
    }

    @Test
    void showsOnlyOnSaleDishesFromTheRequestedStore() throws Exception {
        mvc.perform(get("/api/v1/stores/7/dishes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[2].stock").value(0));

        mvc.perform(get("/api/v1/stores/7/dishes").param("category", "盖饭").param("q", "菌菇"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(43));

        mvc.perform(get("/api/v1/dishes/45"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void returnsStructuredErrorsForInvalidParametersAndUnknownStores() throws Exception {
        mvc.perform(get("/api/v1/stores/999/dishes"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mvc.perform(get("/api/v1/stores").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.code").value("INVALID_ARGUMENT"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());

        mvc.perform(get("/api/v1/dishes/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ARGUMENT"));
    }

    @Test
    void returnsAnEmptyPageEvenForVeryLargePageNumbers() throws Exception {
        mvc.perform(get("/api/v1/stores").param("page", Long.toString(Long.MAX_VALUE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(3));
    }
}
