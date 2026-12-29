package io.github.gzj2006.waimai.auth;

import io.github.gzj2006.waimai.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final JdbcClient db;
    private final SecureRandom random = new SecureRandom();
    private final Pbkdf2PasswordEncoder passwords = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    private final String dummyPasswordHash = passwords.encode("未注册账号校验");

    public AuthService(JdbcClient db) {
        this.db = db;
    }

    @Transactional
    public Account register(Credentials input) {
        try {
            db.sql("INSERT INTO users (email, password_hash, role) VALUES (:email, :password, 'CUSTOMER')")
                    .param("email", input.email()).param("password", passwords.encode(input.password())).update();
        } catch (DuplicateKeyException error) {
            throw ApiException.conflict("EMAIL_ALREADY_REGISTERED", "该邮箱已注册");
        }
        return db.sql("SELECT * FROM users WHERE email = :email").param("email", input.email())
                .query((rs, row) -> account(rs)).single();
    }

    @Transactional
    public Session login(Credentials input) {
        var stored = db.sql("SELECT * FROM users WHERE email = :email FOR SHARE").param("email", input.email())
                .query((rs, row) -> new StoredAccount(account(rs), rs.getString("password_hash"))).optional();
        String hash = stored.map(StoredAccount::passwordHash).orElse(dummyPasswordHash);
        if (!passwords.matches(input.password(), hash) || stored.isEmpty()) {
            throw ApiException.unauthorized("邮箱或密码错误");
        }
        Account user = requireEnabled(stored.get().user());
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        Instant expiresAt = Instant.now().plus(24, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS);
        db.sql("INSERT INTO sessions (token_hash, user_id, expires_at) VALUES (:token, :id, :expires)")
                .param("token", digest(token)).param("id", user.id())
                .param("expires", Timestamp.from(expiresAt)).update();
        return new Session(token, expiresAt, user);
    }

    public Account requireUser(String authorization) {
        return findUser(tokenHash(authorization));
    }

    public Account requireCustomer(String authorization) {
        Account user = requireUser(authorization);
        if (user.role() != Account.Role.CUSTOMER) {
            throw ApiException.forbidden("此接口仅向顾客开放");
        }
        return user;
    }

    public Account requireRole(String authorization, Account.Role role) {
        Account user = requireUser(authorization);
        if (user.role() != role) throw ApiException.forbidden("当前账号无权进行此操作");
        return user;
    }

    @Transactional
    public void logout(String authorization) {
        byte[] hash = tokenHash(authorization);
        findUser(hash);
        db.sql("DELETE FROM sessions WHERE token_hash = :token").param("token", hash).update();
    }

    private Account findUser(byte[] hash) {
        Account user = db.sql("""
                SELECT u.* FROM sessions s JOIN users u ON u.id = s.user_id
                WHERE s.token_hash = :token AND s.expires_at > CURRENT_TIMESTAMP(6)
                """).param("token", hash).query((rs, row) -> account(rs)).optional()
                .orElseThrow(() -> ApiException.unauthorized("会话已失效，请重新登录"));
        return requireEnabled(user);
    }

    private static Account requireEnabled(Account user) {
        if (!user.enabled()) {
            throw ApiException.forbidden("该账号已被停用");
        }
        return user;
    }

    private static Account account(ResultSet rs) throws SQLException {
        return new Account(rs.getLong("id"), rs.getString("email"),
                Account.Role.valueOf(rs.getString("role")), rs.getBoolean("enabled"), rs.getObject("store_id", Long.class));
    }

    private static byte[] tokenHash(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw ApiException.unauthorized("请先登录");
        }
        String token = authorization.substring(7);
        if (!token.matches("[A-Za-z0-9_-]{43}")) {
            throw ApiException.unauthorized("会话无效，请重新登录");
        }
        return digest(token);
    }

    private static byte[] digest(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 unavailable", error);
        }
    }

    private record StoredAccount(Account user, String passwordHash) {}
    public record Session(String accessToken, Instant expiresAt, Account user) {}
}
