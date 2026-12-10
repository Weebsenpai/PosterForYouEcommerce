package com.pfy.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import com.pfy.analytics.AnalyticsService;
import com.pfy.common.ApiException;
import com.pfy.notify.NotificationService;
import com.pfy.security.JwtService;
import com.pfy.security.Role;
import com.pfy.user.AuthDtos.AuthResponse;
import com.pfy.user.AuthDtos.ChangePasswordRequest;
import com.pfy.user.AuthDtos.LoginRequest;
import com.pfy.user.AuthDtos.RegisterRequest;
import com.pfy.user.AuthDtos.UpdateProfileRequest;
import com.pfy.user.UserRepository.UserRow;

@Service
public class AuthService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final JwtService jwt;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);
    /** Compared against when the email is unknown so unknown/known emails take the same time (no user enumeration). */
    private final String dummyHash = encoder.encode("not-a-real-password");

    private final AnalyticsService analytics;
    private final NotificationService notify;
    private final JdbcClient jdbc;
    private final String frontendUrl;
    private final SecureRandom random = new SecureRandom();

    public AuthService(UserRepository users, JwtService jwt, AnalyticsService analytics, NotificationService notify, JdbcClient jdbc,
                       @Value("${PFY_FRONTEND_URL:http://localhost:4200}") String frontendUrl) {
        this.users = users;
        this.jwt = jwt;
        this.analytics = analytics;
        this.notify = notify;
        this.jdbc = jdbc;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    public AuthResponse register(RegisterRequest req) {
        Role role;
        try {
            role = req.role() == null || req.role().isBlank() ? Role.BUYER : Role.from(req.role());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Invalid role");
        }
        if (role == Role.ADMIN) throw ApiException.forbidden("Admin accounts cannot be self-registered");
        checkPasswordBytes(req.password());

        String email = normalizeEmail(req.email());
        try {
            long id = users.insert(req.name().trim(), email, encoder.encode(req.password()), role);
            UserRow row = users.findById(id).orElseThrow();
            notify.welcome(row.name(), row.email(), role.name().toLowerCase());
            return new AuthResponse(row.toDto(), jwt.issue(row.id(), row.role()));
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("An account with this email already exists");
        }
    }

    public AuthResponse login(LoginRequest req) {
        UserRow row = users.findByEmail(normalizeEmail(req.email())).orElse(null);
        String hash = row == null ? dummyHash : row.passwordHash();
        boolean ok = matches(req.password(), hash);
        if (row == null || !ok) throw ApiException.unauthorized("Invalid email or password");
        if ("blocked".equals(row.status())) {
            throw ApiException.forbidden("This account has been blocked. Please contact support.");
        }
        if (!row.active()) throw ApiException.forbidden("This account is inactive. Please contact support.");
        users.touchLogin(row.id());
        analytics.login(row.id());
        return new AuthResponse(row.toDto(), jwt.issue(row.id(), row.role()));
    }

    public UserDto me(long userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.unauthorized("Account no longer exists")).toDto();
    }

    public UserDto updateProfile(long userId, UpdateProfileRequest req) {
        UserRow cur = users.findById(userId).orElseThrow(() -> ApiException.unauthorized("Account no longer exists"));
        users.updateProfile(userId,
                req.name() != null ? req.name().trim() : cur.name(),
                req.phone() != null ? req.phone().trim() : cur.phone(),
                req.avatar() != null ? validUrl(req.avatar()) : cur.avatar(),
                req.address() != null ? req.address() : cur.address());
        return users.findById(userId).orElseThrow().toDto();
    }

    public void changePassword(long userId, ChangePasswordRequest req) {
        UserRow cur = users.findById(userId).orElseThrow(() -> ApiException.unauthorized("Account no longer exists"));
        if (!matches(req.currentPassword(), cur.passwordHash())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        checkPasswordBytes(req.newPassword());
        users.updatePassword(userId, encoder.encode(req.newPassword()));
        notify.passwordChanged(cur.email(), cur.name());
    }

    /** A person can ask for this many reset emails in any 24 hours. Every other email is unlimited. */
    static final int MAX_RESET_EMAILS_PER_DAY = 3;

    /**
     * Emails a one-time link valid for 30 minutes. Does nothing (silently) for unknown or disabled accounts, and once
     * the account has had {@value #MAX_RESET_EMAILS_PER_DAY} reset emails in the last 24 hours. The answer is the same
     * in every case, so nobody can tell from it whether an account exists.
     */
    public void forgotPassword(String rawEmail) {
        UserRow row = users.findByEmail(normalizeEmail(rawEmail)).orElse(null);
        if (row == null || !row.active()) return;
        Instant now = Instant.now();
        long recent = jdbc.sql("SELECT COUNT(*) FROM password_resets WHERE user_id = :u AND created_at > :since")
                .param("u", row.id()).param("since", Timestamp.from(now.minus(24, ChronoUnit.HOURS)))
                .query(Long.class).single();
        if (recent >= MAX_RESET_EMAILS_PER_DAY) {
            log.info("Reset email not sent: user {} already had {} in the last 24 hours", row.id(), recent);
            return;
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.sql("UPDATE password_resets SET used = TRUE WHERE user_id = :u AND used = FALSE").param("u", row.id()).update();
        jdbc.sql("INSERT INTO password_resets (token_hash, user_id, expires_at, used, created_at) VALUES (:h, :u, :e, FALSE, :c)")
                .param("h", sha256(token)).param("u", row.id())
                .param("e", Timestamp.from(now.plus(30, ChronoUnit.MINUTES))).param("c", Timestamp.from(now)).update();
        notify.passwordReset(row.email(), row.name(), frontendUrl + "/auth/reset?token=" + token);
    }

    public void resetPassword(String token, String newPassword) {
        checkPasswordBytes(newPassword);
        String hash = sha256(token.trim());
        Long userId = jdbc.sql("SELECT user_id FROM password_resets WHERE token_hash = :h AND used = FALSE AND expires_at > :now")
                .param("h", hash).param("now", Timestamp.from(Instant.now())).query(Long.class).optional().orElse(null);
        // Marking it used first makes the token single-use even under concurrent requests.
        int claimed = userId == null ? 0 : jdbc.sql("UPDATE password_resets SET used = TRUE WHERE token_hash = :h AND used = FALSE")
                .param("h", hash).update();
        if (userId == null || claimed != 1) throw ApiException.badRequest("This reset link is invalid or has expired");
        users.updatePassword(userId, encoder.encode(newPassword));
        users.findById(userId).ifPresent(u -> notify.passwordChanged(u.email(), u.name()));
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public long createUserDirect(String name, String email, String password, Role role) {
        return users.insert(name, normalizeEmail(email), encoder.encode(password), role);
    }

    private boolean matches(String raw, String hash) {
        // bcrypt only reads 72 bytes; refuse longer input instead of silently truncating
        if (raw.getBytes(StandardCharsets.UTF_8).length > 72) return false;
        return encoder.matches(raw, hash);
    }

    private static void checkPasswordBytes(String pw) {
        if (pw.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("Password is too long");
        }
    }

    private static String normalizeEmail(String e) {
        return e.trim().toLowerCase();
    }

    private static String validUrl(String url) {
        String u = url.trim();
        if (!u.isEmpty() && !(u.startsWith("https://") || u.startsWith("http://"))) {
            throw ApiException.badRequest("Avatar must be an http(s) URL");
        }
        return u;
    }
}
