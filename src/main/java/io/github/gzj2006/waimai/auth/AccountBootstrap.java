package io.github.gzj2006.waimai.auth;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AccountBootstrap implements ApplicationRunner {
    private final JdbcClient db;
    private final Environment env;
    public AccountBootstrap(JdbcClient db, Environment env) { this.db = db; this.env = env; }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        create("WAIMAI_ADMIN_EMAIL", "WAIMAI_ADMIN_PASSWORD", "ADMIN", null);
        for (long store : db.sql("SELECT id FROM stores ORDER BY id").query(Long.class).list())
            create("WAIMAI_MERCHANT_" + store + "_EMAIL", "WAIMAI_MERCHANT_" + store + "_PASSWORD", "MERCHANT", store);
    }

    private void create(String emailKey, String passwordKey, String role, Long store) {
        String email = env.getProperty(emailKey);
        String password = env.getProperty(passwordKey);
        if (email == null && password == null) return;
        if (email == null || password == null || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
                || email.length() > 254 || password.length() < 12 || password.length() > 64)
            throw new IllegalStateException("请配置有效的 " + emailKey + " 及 12 至 64 字符密码");
        email = email.strip().toLowerCase(java.util.Locale.ROOT);
        var existing = db.sql("SELECT role, store_id FROM users WHERE email = ?").param(email)
                .query((rs, i) -> new Account(0, "", Account.Role.valueOf(rs.getString(1)), true, rs.getObject(2, Long.class))).optional();
        if (existing.isPresent()) {
            if (!existing.get().role().name().equals(role) || !java.util.Objects.equals(store, existing.get().storeId()))
                throw new IllegalStateException("初始化账号与已有账号身份冲突");
            return; // Restart never resets passwords.
        }
        db.sql("INSERT INTO users (email, password_hash, role, store_id) VALUES (?, ?, ?, ?)")
                .params(email, Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8().encode(password), role, store).update();
    }
}
