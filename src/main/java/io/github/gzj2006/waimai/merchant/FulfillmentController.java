package io.github.gzj2006.waimai.merchant;

import io.github.gzj2006.waimai.auth.*;
import io.github.gzj2006.waimai.order.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/merchant/orders")
public class FulfillmentController {
    private final AuthService auth;
    private final FulfillmentService fulfillment;
    public FulfillmentController(AuthService auth, FulfillmentService fulfillment) { this.auth=auth; this.fulfillment=fulfillment; }
    private long store(HttpServletRequest r) { return auth.requireRole(r.getHeader("Authorization"), Account.Role.MERCHANT).storeId(); }
    @GetMapping public Object list(HttpServletRequest r, @RequestParam(required=false) String orderNo,
            @RequestParam(required=false) OrderService.State state, @RequestParam(defaultValue="1") long page,
            @RequestParam(defaultValue="20") int size) { return fulfillment.list(store(r),orderNo,state,page,size); }
    @GetMapping("/{id}") public Object detail(HttpServletRequest r, @PathVariable long id) { return fulfillment.detail(store(r),id); }
    @PostMapping("/{id}/accept") public Object accept(HttpServletRequest r, @PathVariable long id) { return fulfillment.advance(store(r),id,"accept",null,null); }
    @PostMapping("/{id}/deliver") public Object deliver(HttpServletRequest r, @PathVariable long id) { return fulfillment.advance(store(r),id,"deliver",null,null); }
    @PostMapping("/{id}/dispatch") public Object dispatch(HttpServletRequest r, @PathVariable long id, @Valid @RequestBody FulfillmentService.Delivery body) { return fulfillment.advance(store(r),id,"dispatch",body,null); }
    @PostMapping("/{id}/reject") public Object reject(HttpServletRequest r, @PathVariable long id, @Valid @RequestBody FulfillmentService.Reject body) { return fulfillment.advance(store(r),id,"reject",null,body); }
}
