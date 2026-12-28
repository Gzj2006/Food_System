package io.github.gzj2006.waimai.cart;

import io.github.gzj2006.waimai.catalog.CatalogService;
import io.github.gzj2006.waimai.catalog.Dish;
import io.github.gzj2006.waimai.web.ApiException;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {
    private final JdbcClient db;
    private final CatalogService catalog;

    public CartService(JdbcClient db, CatalogService catalog) {
        this.db = db;
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public Cart get(long userId, long storeId) {
        var store = catalog.getStore(storeId);
        List<CartLine> items = db.sql("""
                SELECT c.dish_id, c.quantity, d.name, d.price_fen,
                       (d.status = 'ON_SALE' AND d.deleted_at IS NULL AND d.stock >= c.quantity) AS in_stock
                FROM cart_items c JOIN dishes d ON d.id = c.dish_id AND d.store_id = c.store_id
                WHERE c.user_id = :user AND c.store_id = :store ORDER BY c.dish_id
                """).param("user", userId).param("store", storeId)
                .query((rs, row) -> new CartLine(rs.getLong("dish_id"), rs.getInt("quantity"),
                        rs.getLong("price_fen"), rs.getString("name"), store.isOpen() && rs.getBoolean("in_stock")))
                .list();
        long subtotal = items.stream().filter(CartLine::available)
                .mapToLong(item -> item.priceFen() * item.quantity()).sum();
        return new Cart(storeId, items, subtotal, store.minOrderFen(), store.deliveryFeeFen());
    }

    @Transactional
    public CartLine setQuantity(long userId, long storeId, long dishId, int quantity) {
        var store = catalog.readStoreForCartWrite(storeId);
        Dish dish = catalog.readDishForCartWrite(dishId);
        if (dish.storeId() != storeId) {
            throw ApiException.conflict("DISH_STORE_MISMATCH", "该菜品不属于当前门店");
        }
        if (!store.isOpen() || dish.status() != Dish.Status.ON_SALE) {
            throw ApiException.conflict("ITEM_UNAVAILABLE", "门店休息中或菜品已下架");
        }
        if (quantity > dish.stock()) {
            throw ApiException.conflict("OUT_OF_STOCK", "菜品库存不足");
        }
        db.sql("""
                INSERT INTO cart_items (user_id, store_id, dish_id, quantity)
                VALUES (:user, :store, :dish, :quantity) AS incoming
                ON DUPLICATE KEY UPDATE quantity = incoming.quantity
                """).param("user", userId).param("store", storeId).param("dish", dishId)
                .param("quantity", quantity).update();
        return new CartLine(dishId, quantity, dish.priceFen(), dish.name(), true);
    }

    public void remove(long userId, long storeId, long dishId) {
        catalog.getStore(storeId);
        db.sql("DELETE FROM cart_items WHERE user_id = :user AND store_id = :store AND dish_id = :dish")
                .param("user", userId).param("store", storeId).param("dish", dishId).update();
    }

    public record Cart(long storeId, List<CartLine> items, long subtotalFen, long minOrderFen, long deliveryFeeFen) {}
    public record CartLine(long dishId, int quantity, long priceFen, String name, boolean available) {}
}
