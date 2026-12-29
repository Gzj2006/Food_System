package io.github.gzj2006.waimai.catalog;

import io.github.gzj2006.waimai.web.ApiException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {
    private final CatalogService catalog;
    private final io.github.gzj2006.waimai.auth.AuthService auth;
    private final io.github.gzj2006.waimai.admin.ActivityService activities;

    public CatalogController(CatalogService catalog, io.github.gzj2006.waimai.auth.AuthService auth,
                             io.github.gzj2006.waimai.admin.ActivityService activities) {
        this.catalog = catalog;
        this.auth = auth;
        this.activities = activities;
    }

    @GetMapping("/stores")
    public Page<Store> listStores(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean isOpen,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") int size
    ) {
        requireValidPage(page, size);
        requireMaxLength(q, "q", 80);
        return catalog.listStores(q, isOpen, page, size);
    }

    @GetMapping("/stores/{id}")
    public Store getStore(@PathVariable long id) {
        requirePositiveId(id);
        return catalog.getStore(id);
    }

    @GetMapping("/stores/{storeId}/dishes")
    public Page<Dish> listDishes(
            @PathVariable long storeId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") int size
    ) {
        requirePositiveId(storeId);
        requireValidPage(page, size);
        requireMaxLength(q, "q", 80);
        requireMaxLength(category, "category", 40);
        return catalog.listDishes(storeId, q, category, page, size);
    }

    @GetMapping("/dishes/{id}")
    public Dish getDish(@PathVariable long id, @org.springframework.web.bind.annotation.RequestHeader(value="Authorization",required=false) String authorization) {
        requirePositiveId(id);
        var user = authorization == null ? null : auth.requireUser(authorization);
        var dish = catalog.getDish(id);
        if (user != null && user.role() == io.github.gzj2006.waimai.auth.Account.Role.CUSTOMER) activities.view(user.id(),id);
        return dish;
    }

    private static void requireValidPage(long page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw ApiException.badRequest("页码须大于 0，每页条数须在 1 到 100 之间");
        }
    }

    private static void requirePositiveId(long id) {
        if (id < 1) {
            throw ApiException.badRequest("资源编号须大于 0");
        }
    }

    private static void requireMaxLength(String value, String parameter, int maxLength) {
        if (value != null && value.codePointCount(0, value.length()) > maxLength) {
            throw ApiException.badRequest(parameter + " 最多允许 " + maxLength + " 个字符");
        }
    }
}
