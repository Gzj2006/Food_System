package io.github.gzj2006.waimai.catalog;

import io.github.gzj2006.waimai.web.ApiException;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

import static io.github.gzj2006.waimai.catalog.Dish.Status.OFF_SALE;
import static io.github.gzj2006.waimai.catalog.Dish.Status.ON_SALE;

@Service
public class CatalogService {
    private final List<Store> stores = List.of(
            new Store(7, "巷口饭铺", true, 2_000, 200, 0),
            new Store(8, "鲜汤面馆", true, 1_500, 300, 0),
            new Store(9, "四季茶铺", false, 1_200, 200, 0)
    );

    private final List<Dish> dishes = List.of(
            new Dish(42, 7, "鸡腿饭", "盖饭", 1_800, 20, ON_SALE, "卤鸡腿配米饭和时蔬。", 0),
            new Dish(43, 7, "菌菇牛肉饭", "盖饭", 2_200, 12, ON_SALE, "菌菇与牛肉片现炒。", 0),
            new Dish(44, 7, "桂花酸梅汤", "饮品", 600, 0, ON_SALE, "当日售罄。", 0),
            new Dish(45, 7, "红烧排骨饭", "盖饭", 2_600, 8, OFF_SALE, "暂未上架。", 0),
            new Dish(51, 8, "番茄鸡蛋面", "汤面", 1_600, 18, ON_SALE, "番茄汤底配手工面。", 0),
            new Dish(52, 8, "鲜肉小馄饨", "小吃", 1_200, 15, ON_SALE, "薄皮鲜肉馅。", 0),
            new Dish(61, 9, "柠檬红茶", "饮品", 1_200, 10, ON_SALE, "冷泡红茶加鲜柠檬。", 0)
    );

    public Page<Store> listStores(String query, Boolean open, long page, int size) {
        String keyword = normalize(query);
        List<Store> matches = stores.stream()
                .filter(store -> open == null || store.isOpen() == open)
                .filter(store -> normalize(store.name()).contains(keyword))
                .toList();
        return Page.of(matches, page, size);
    }

    public Store getStore(long id) {
        return stores.stream()
                .filter(store -> store.id() == id)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("门店不存在"));
    }

    public Page<Dish> listDishes(long storeId, String query, String category, long page, int size) {
        getStore(storeId);
        String keyword = normalize(query);
        String categoryFilter = normalize(category);
        List<Dish> matches = dishes.stream()
                .filter(dish -> dish.storeId() == storeId && dish.status() == ON_SALE)
                .filter(dish -> categoryFilter.isEmpty() || normalize(dish.category()).equals(categoryFilter))
                .filter(dish -> normalize(dish.name()).contains(keyword)
                        || normalize(dish.description()).contains(keyword))
                .toList();
        return Page.of(matches, page, size);
    }

    public Dish getDish(long id) {
        return dishes.stream()
                .filter(dish -> dish.id() == id && dish.status() == ON_SALE)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("菜品不存在或已下架"));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }
}
