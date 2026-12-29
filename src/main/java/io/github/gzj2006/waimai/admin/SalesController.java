package io.github.gzj2006.waimai.admin;

import io.github.gzj2006.waimai.auth.*;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class SalesController {
    private final AuthService auth;
    private final SalesService sales;
    public SalesController(AuthService auth,SalesService sales) { this.auth=auth;this.sales=sales; }
    @GetMapping("/merchant/reports/sales")
    public Object merchant(HttpServletRequest r,@RequestParam LocalDate from,@RequestParam LocalDate to) {
        var user=auth.requireRole(r.getHeader("Authorization"),Account.Role.MERCHANT);
        return sales.sales(user.storeId(),from,to);
    }
    @GetMapping("/admin/reports/sales")
    public Object admin(HttpServletRequest r,@RequestParam LocalDate from,@RequestParam LocalDate to,
            @RequestParam(required=false) Long storeId) {
        auth.requireRole(r.getHeader("Authorization"),Account.Role.ADMIN);
        return sales.sales(storeId,from,to);
    }
}
