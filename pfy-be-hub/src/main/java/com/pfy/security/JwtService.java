package com.pfy.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfy.config.AppProperties;

/**
 * Minimal HS256 JWT (header.payload.signature). Hand-rolled to avoid a dependency:
 * the algorithm is pinned (no "alg" negotiation, so no alg=none attacks), signatures are compared in
 * constant time, and expiry is mandatory.
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder D64 = Base64.getUrlDecoder();
    private static final String HEADER =
            B64.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

    private final byte[] key;
    private final long ttlSeconds;
    private final ObjectMapper mapper;

    public JwtService(AppProperties props, ObjectMapper mapper, Environment env) {
        this.mapper = mapper;
        boolean prod = env != null && env.acceptsProfiles(Profiles.of("prod"));
        this.ttlSeconds = props.jwt().ttlHours() * 3600L;
        String secret = props.jwt().secret();
        if ((secret == null || secret.isBlank()) && prod) {
            throw new IllegalStateException("PFY_JWT_SECRET must be set when running with the prod profile");
        }
        if (secret == null || secret.isBlank()) {
            log.warn("PFY_JWT_SECRET is not set: using a random key. Tokens will be invalid after a restart "
                    + "and will not work across multiple instances. Set PFY_JWT_SECRET (>= 32 chars) for production.");
            key = new byte[48];
            new SecureRandom().nextBytes(key);
        } else {
            key = secret.getBytes(StandardCharsets.UTF_8);
            if (key.length < 32) {
                throw new IllegalStateException("PFY_JWT_SECRET must be at least 32 characters");
            }
        }
    }

    public String issue(long userId, Role role) {
        long now = Instant.now().getEpochSecond();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", Long.toString(userId));
        claims.put("role", role.wire());
        claims.put("iat", now);
        claims.put("exp", now + ttlSeconds);
        try {
            String signingInput = HEADER + "." + B64.encodeToString(mapper.writeValueAsBytes(claims));
            return signingInput + "." + B64.encodeToString(hmac(signingInput));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Returns the caller if the token is well-formed, correctly signed and unexpired; otherwise empty. */
    public Optional<AuthUser> parse(String token) {
        try {
            if (token == null || token.length() > 2048) return Optional.empty();
            String[] parts = token.split("\\.", -1);
            if (parts.length != 3 || !HEADER.equals(parts[0])) return Optional.empty();

            byte[] expected = hmac(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(expected, D64.decode(parts[2]))) return Optional.empty();

            JsonNode claims = mapper.readTree(D64.decode(parts[1]));
            if (claims.path("exp").asLong(0) <= Instant.now().getEpochSecond()) return Optional.empty();
            return Optional.of(new AuthUser(Long.parseLong(claims.path("sub").asText()),
                    Role.from(claims.path("role").asText())));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private byte[] hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
