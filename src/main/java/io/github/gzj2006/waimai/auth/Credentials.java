package io.github.gzj2006.waimai.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;

public record Credentials(
        @NotBlank(message = "请输入邮箱")
        @Email(message = "请输入有效的邮箱")
        @Size(max = 254, message = "邮箱最多 254 个字符")
        String email,
        @NotBlank(message = "请输入密码")
        @Size(min = 8, max = 64, message = "密码长度须在 8 到 64 个字符之间")
        String password
) {
    public Credentials {
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
