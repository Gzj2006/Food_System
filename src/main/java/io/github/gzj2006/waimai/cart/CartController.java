package io.github.gzj2006.waimai.cart;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.gzj2006.waimai.auth.AuthService;
import io.github.gzj2006.waimai.web.ApiException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/carts/{storeId}")
public class CartController {
    private final AuthService auth;
    private final CartService cart;

    public CartController(AuthService auth, CartService cart) {
        this.auth = auth;
        this.cart = cart;
    }

    @GetMapping
    public ResponseEntity<CartService.Cart> get(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable long storeId
    ) {
        long user = auth.requireCustomer(authorization).id();
        requirePositive(storeId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cart.get(user, storeId));
    }

    @PutMapping("/items/{dishId}")
    public ResponseEntity<CartService.CartLine> put(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable long storeId, @PathVariable long dishId, @RequestBody JsonNode body
    ) {
        long user = auth.requireCustomer(authorization).id();
        requirePositive(storeId, dishId);
        JsonNode quantity = body.path("quantity");
        if (!body.isObject() || body.size() != 1 || !quantity.isIntegralNumber() || !quantity.canConvertToInt()
                || quantity.intValue() < 1 || quantity.intValue() > 99) {
            throw ApiException.badRequest("请提交 1 到 99 之间的整数份数");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(cart.setQuantity(user, storeId, dishId, quantity.intValue()));
    }

    @DeleteMapping("/items/{dishId}")
    public ResponseEntity<Void> remove(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable long storeId, @PathVariable long dishId
    ) {
        long user = auth.requireCustomer(authorization).id();
        requirePositive(storeId, dishId);
        cart.remove(user, storeId, dishId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private static void requirePositive(long... ids) {
        for (long id : ids) {
            if (id < 1) throw ApiException.badRequest("资源编号须大于 0");
        }
    }
}
