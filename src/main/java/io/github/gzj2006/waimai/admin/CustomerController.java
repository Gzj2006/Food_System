package io.github.gzj2006.waimai.admin;

import io.github.gzj2006.waimai.auth.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/customers")
public class CustomerController {
    public record Enabled(@NotNull Boolean enabled) {}
    private final AuthService auth;
    private final CustomerService customers;
    public CustomerController(AuthService auth,CustomerService customers) { this.auth=auth; this.customers=customers; }
    private void admin(HttpServletRequest r) { auth.requireRole(r.getHeader("Authorization"),Account.Role.ADMIN); }
    @GetMapping public Object list(HttpServletRequest r,@RequestParam(required=false) String q,
            @RequestParam(required=false) Boolean enabled,@RequestParam(defaultValue="1") long page,
            @RequestParam(defaultValue="20") int size) { admin(r);return customers.list(q,enabled,page,size); }
    @PatchMapping("/{id}") public Object enabled(HttpServletRequest r,@PathVariable long id,@Valid @RequestBody Enabled body) {
        admin(r);return customers.enabled(id,body.enabled());
    }
    @GetMapping("/{id}/activities") public Object activities(HttpServletRequest r,@PathVariable long id,
            @RequestParam(required=false) CustomerService.Type type,@RequestParam(required=false) LocalDate from,
            @RequestParam(required=false) LocalDate to,@RequestParam(defaultValue="1") long page,
            @RequestParam(defaultValue="20") int size) { admin(r);return customers.activities(id,type,from,to,page,size); }
}
