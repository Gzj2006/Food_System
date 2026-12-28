package io.github.gzj2006.waimai.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record Account(long id, String email, Role role, boolean enabled, Long storeId) {
    public enum Role {
        CUSTOMER, MERCHANT, ADMIN
    }
}
