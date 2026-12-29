package io.github.gzj2006.waimai.merchant;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.gzj2006.waimai.auth.*;
import io.github.gzj2006.waimai.catalog.Dish;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/merchant")
public class MenuController {
    private final AuthService auth;
    private final MenuService menu;
    public MenuController(AuthService auth, MenuService menu) { this.auth = auth; this.menu = menu; }
    private long store(HttpServletRequest r) { return auth.requireRole(r.getHeader("Authorization"), Account.Role.MERCHANT).storeId(); }
    @GetMapping("/store") public Object getStore(HttpServletRequest r) { return menu.store(store(r)); }
    @PatchMapping("/store") public Object editStore(HttpServletRequest r, @RequestBody JsonNode body) { return menu.editStore(store(r), body); }
    @GetMapping("/dishes") public Object dishes(HttpServletRequest r, @RequestParam(required=false) String q,
            @RequestParam(required=false) String category, @RequestParam(required=false) Dish.Status status,
            @RequestParam(defaultValue="1") long page, @RequestParam(defaultValue="20") int size) {
        return menu.dishes(store(r), q, category, status, page, size);
    }
    @PostMapping("/dishes") public Object create(HttpServletRequest r, @RequestBody JsonNode body) { return ResponseEntity.status(201).body(menu.create(store(r), body)); }
    @PatchMapping("/dishes/{id}") public Object edit(HttpServletRequest r, @PathVariable long id, @RequestBody JsonNode body) { return menu.edit(store(r), id, body); }
    @DeleteMapping("/dishes/{id}") public Object delete(HttpServletRequest r, @PathVariable long id) { menu.delete(store(r), id); return ResponseEntity.noContent().build(); }
}
