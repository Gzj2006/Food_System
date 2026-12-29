package io.github.gzj2006.waimai.merchant;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.gzj2006.waimai.catalog.*;
import io.github.gzj2006.waimai.web.*;
import java.util.*;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MenuService {
    private final JdbcClient db;
    private final CatalogService catalog;
    private static final RowMapper<Dish> DISH = (r, i) -> new Dish(r.getLong("id"), r.getLong("store_id"),
            r.getString("name"), r.getString("category"), r.getLong("price_fen"), r.getInt("stock"),
            Dish.Status.valueOf(r.getString("status")), r.getString("description"), r.getLong("version"));
    public MenuService(JdbcClient db, CatalogService catalog) { this.db = db; this.catalog = catalog; }
    public Store store(long store) { return catalog.getStore(store); }

    public Page<Dish> dishes(long store, String q, String category, Dish.Status status, long page, int size) {
        String where = "FROM dishes WHERE store_id = ? AND deleted_at IS NULL AND name LIKE ? ESCAPE '!'";
        List<Object> args = new ArrayList<>(List.of(store, Queries.contains(q)));
        if (category != null && !category.isBlank()) { where += " AND category = ?"; args.add(category); }
        if (status != null) { where += " AND status = ?"; args.add(status.name()); }
        return Queries.page(db, where, args, "id", DISH, page, size);
    }
    private Dish dish(long store, long id) {
        return db.sql("SELECT * FROM dishes WHERE store_id = ? AND id = ? AND deleted_at IS NULL")
                .params(store, id).query(DISH).optional().orElseThrow(() -> ApiException.notFound("找不到本店菜品"));
    }
    @Transactional
    public Store editStore(long store, JsonNode body) {
        validate(body, true, true);
        var current = catalog.getStore(store);
        update("stores", "id", store, store, body);
        return catalog.getStore(current.id());
    }
    @Transactional
    public Dish create(long store, JsonNode body) {
        validate(body, false, false);
        for (String field : List.of("name", "category", "priceFen", "stock", "status"))
            if (!body.has(field)) throw ApiException.badRequest("缺少菜品字段 " + field);
        var key = new GeneratedKeyHolder();
        db.sql("INSERT INTO dishes (store_id,name,category,price_fen,stock,status,description) VALUES (?,?,?,?,?,?,?)")
                .params(store, body.get("name").asText().strip(), body.get("category").asText().strip(),
                        body.get("priceFen").asLong(), body.get("stock").asInt(), body.get("status").asText(),
                        body.path("description").asText("")).update(key, "id");
        return dish(store, key.getKey().longValue());
    }
    @Transactional
    public Dish edit(long store, long id, JsonNode body) {
        validate(body, false, true);
        dish(store, id);
        update("dishes", "store_id", store, id, body);
        return dish(store, id);
    }
    @Transactional
    public void delete(long store, long id) {
        int changed = db.sql("UPDATE dishes SET deleted_at = CURRENT_TIMESTAMP(6), version = version + 1 WHERE store_id = ? AND id = ? AND deleted_at IS NULL")
                .params(store, id).update();
        if (changed == 0 && db.sql("SELECT COUNT(*) FROM dishes WHERE store_id = ? AND id = ?").params(store, id).query(Integer.class).single() == 0)
            throw ApiException.notFound("找不到本店菜品");
    }
    private static final Map<String, String> COLUMNS = Map.of("name","name","category","category",
            "priceFen","price_fen","stock","stock","status","status","description","description",
            "isOpen","is_open","minOrderFen","min_order_fen","deliveryFeeFen","delivery_fee_fen");
    private void update(String table, String scope, long store, long id, JsonNode body) {
        List<String> changes = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        body.fields().forEachRemaining(entry -> {
            if (!entry.getKey().equals("version")) {
                changes.add(COLUMNS.get(entry.getKey()) + " = ?");
                JsonNode v = entry.getValue();
                args.add(v.isTextual() ? v.asText().strip() : v.isBoolean() ? v.booleanValue() : v.longValue());
            }
        });
        args.add(store); args.add(id); args.add(body.get("version").longValue());
        int changed = db.sql("UPDATE " + table + " SET " + String.join(", ", changes)
                + ", version = version + 1 WHERE " + scope + " = ? AND id = ? AND version = ?"
                + (table.equals("dishes") ? " AND deleted_at IS NULL" : "")).params(args).update();
        if (changed != 1) throw ApiException.conflict("VERSION_CONFLICT", "资料或库存已更新，请刷新后重新编辑");
    }
    private void validate(JsonNode body, boolean store, boolean patch) {
        Set<String> allowed = new HashSet<>(store ? Set.of("name","isOpen","minOrderFen","deliveryFeeFen")
                : Set.of("name","category","priceFen","stock","status","description"));
        if (patch) allowed.add("version");
        if (!body.isObject() || body.size() < (patch ? 2 : 1)) throw ApiException.badRequest("请提交需要修改的字段和版本号");
        body.fields().forEachRemaining(e -> {
            String k = e.getKey(); JsonNode v = e.getValue();
            if (!allowed.contains(k) || v.isNull()) throw ApiException.badRequest("不支持的字段 " + k);
            switch (k) {
                case "version", "stock", "minOrderFen", "deliveryFeeFen", "priceFen" -> {
                    long max = k.equals("stock") ? 1000000 : k.equals("version") ? Long.MAX_VALUE : 100000000;
                    if (!v.isIntegralNumber() || !v.canConvertToLong() || v.longValue() < (k.equals("priceFen") ? 1 : 0) || v.longValue() > max)
                        throw ApiException.badRequest("金额、库存或版本号超出允许范围");
                }
                case "isOpen" -> { if (!v.isBoolean()) throw ApiException.badRequest("营业状态须为布尔值"); }
                default -> {
                    int max = k.equals("name") ? (store ? 60 : 80) : k.equals("category") ? 40 : 500;
                    if (!v.isTextual() || v.asText().length() > max || (!k.equals("description") && v.asText().isBlank()))
                        throw ApiException.badRequest("文字内容为空或过长");
                    if (k.equals("status") && !Set.of("ON_SALE", "OFF_SALE").contains(v.asText()))
                        throw ApiException.badRequest("不支持的菜品状态");
                }
            }
        });
        if (patch && !body.has("version")) throw ApiException.badRequest("缺少版本号");
    }
}
