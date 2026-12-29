package io.github.gzj2006.waimai.order;

import io.github.gzj2006.waimai.auth.AuthService;
import io.github.gzj2006.waimai.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final AuthService auth;
    private final OrderService orders;
    private final FulfillmentService fulfillment;

    public OrderController(AuthService auth, OrderService orders, FulfillmentService fulfillment) {
        this.auth = auth;
        this.orders = orders;
        this.fulfillment = fulfillment;
    }

    private long customer(HttpServletRequest request) {
        return auth.requireCustomer(request.getHeader("Authorization")).id();
    }

    private ResponseEntity<?> result(int status, Object data) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(data);
    }

    @PostMapping
    public ResponseEntity<?> place(HttpServletRequest request, @RequestBody @Valid Checkout checkout) {
        long user = customer(request);
        String key = request.getHeader("Idempotency-Key");
        if (key == null || key.isBlank() || key.length() < 8 || key.length() > 64) {
            throw ApiException.badRequest("请提供长度为 8 到 64 的结算请求标识");
        }
        var placed = orders.place(user, key, checkout);
        return result(placed.created() ? 201 : 200, placed.order());
    }

    @GetMapping
    public ResponseEntity<?> list(HttpServletRequest request,
            @RequestParam(required = false) OrderService.State state,
            @RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "20") int size) {
        return result(200, orders.list(customer(request), state, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> detail(HttpServletRequest request, @PathVariable long id) {
        return result(200, orders.detail(customer(request), id));
    }

    @PostMapping("/{id}/pay")
    public ResponseEntity<?> pay(HttpServletRequest request, @PathVariable long id) {
        return result(200, orders.pay(customer(request), id));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<?> cancel(HttpServletRequest request, @PathVariable long id) {
        return result(200, orders.cancel(customer(request), id));
    }

    @PostMapping("/{id}/confirm")
    public ResponseEntity<?> confirm(HttpServletRequest request, @PathVariable long id) {
        return result(200, fulfillment.confirm(customer(request), id));
    }
}
