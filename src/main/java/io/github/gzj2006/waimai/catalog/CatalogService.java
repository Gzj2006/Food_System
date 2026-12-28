package io.github.gzj2006.waimai.catalog;

import io.github.gzj2006.waimai.web.ApiException;
import java.util.List;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CatalogService {
    private static final RowMapper<Store> STORE = (rs, row) -> new Store(
            rs.getLong("id"), rs.getString("name"), rs.getBoolean("is_open"),
            rs.getLong("min_order_fen"), rs.getLong("delivery_fee_fen"), rs.getLong("version"));

    private static final RowMapper<Dish> DISH = (rs, row) -> new Dish(
            rs.getLong("id"), rs.getLong("store_id"), rs.getString("name"), rs.getString("category"),
            rs.getLong("price_fen"), rs.getInt("stock"), Dish.Status.valueOf(rs.getString("status")),
            rs.getString("description"), rs.getLong("version"));

    private final JdbcClient db;

    public CatalogService(JdbcClient db) {
        this.db = db;
    }

    public Page<Store> listStores(String query, Boolean open, long page, int size) {
        var params = new MapSqlParameterSource()
                .addValue("keyword", contains(query));
        String where = " FROM stores WHERE LOWER(name) LIKE LOWER(:keyword) ESCAPE '!'";
        if (open != null) {
            where += " AND is_open = :open";
            params.addValue("open", open);
        }
        return page(where, params, page, size, STORE);
    }

    public Store getStore(long id) {
        return findStore(id, "");
    }

    // Hold a shared lock while a cart write checks the current store and dish.
    public Store readStoreForCartWrite(long id) {
        return findStore(id, " FOR SHARE");
    }

    private Store findStore(long id, String lock) {
        return db.sql("SELECT * FROM stores WHERE id = :id" + lock).param("id", id)
                .query(STORE).optional().orElseThrow(() -> ApiException.notFound("门店不存在"));
    }

    public Page<Dish> listDishes(long storeId, String query, String category, long page, int size) {
        getStore(storeId);
        var params = new MapSqlParameterSource()
                .addValue("storeId", storeId).addValue("keyword", contains(query));
        String where = """
                 FROM dishes WHERE store_id = :storeId AND status = 'ON_SALE' AND deleted_at IS NULL
                 AND (LOWER(name) LIKE LOWER(:keyword) ESCAPE '!' OR LOWER(description) LIKE LOWER(:keyword) ESCAPE '!')
                """;
        if (category != null && !category.isBlank()) {
            where += " AND LOWER(category) = LOWER(:category)";
            params.addValue("category", category.strip());
        }
        return page(where, params, page, size, DISH);
    }

    public Dish getDish(long id) {
        return db.sql("SELECT * FROM dishes WHERE id = :id AND status = 'ON_SALE' AND deleted_at IS NULL")
                .param("id", id).query(DISH).optional()
                .orElseThrow(() -> ApiException.notFound("菜品不存在或已下架"));
    }

    public Dish readDishForCartWrite(long id) {
        return db.sql("SELECT * FROM dishes WHERE id = :id AND deleted_at IS NULL FOR SHARE")
                .param("id", id).query(DISH).optional()
                .orElseThrow(() -> ApiException.notFound("菜品不存在"));
    }

    private <T> Page<T> page(String where, MapSqlParameterSource params,
                             long page, int size, RowMapper<T> mapper) {
        long total = db.sql("SELECT COUNT(*)" + where).paramSource(params).query(Long.class).single();
        if (total == 0 || page - 1 > (total - 1) / size) {
            return new Page<>(List.of(), total, page, size);
        }
        var items = db.sql("SELECT *" + where + " ORDER BY id LIMIT :size OFFSET :offset")
                .paramSource(params.addValue("size", size).addValue("offset", (page - 1) * size))
                .query(mapper).list();
        return new Page<>(items, total, page, size);
    }

    private static String contains(String query) {
        return "%" + (query == null ? "" : query.strip().replace("!", "!!")
                .replace("%", "!%").replace("_", "!_")) + "%";
    }
}
