package com.pfy.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Base64;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfy.config.AppProperties;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-1234";

    private JwtService service(String secret, int ttlHours) {
        return new JwtService(new AppProperties(new AppProperties.Jwt(secret, ttlHours), null, null, null, null, 0, null),
                new ObjectMapper(), null);
    }

    @Test
    void roundTrip() {
        JwtService jwt = service(SECRET, 1);
        AuthUser u = jwt.parse(jwt.issue(42, Role.SELLER)).orElseThrow();
        assertEquals(42, u.id());
        assertEquals(Role.SELLER, u.role());
    }

    @Test
    void rejectsTamperedPayload() {
        JwtService jwt = service(SECRET, 1);
        String[] p = jwt.issue(3, Role.BUYER).split("\\.");
        String forged = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"1\",\"role\":\"admin\",\"exp\":99999999999}".getBytes());
        assertTrue(jwt.parse(p[0] + "." + forged + "." + p[2]).isEmpty());
    }

    @Test
    void rejectsAlgNone() {
        JwtService jwt = service(SECRET, 1);
        Base64.Encoder e = Base64.getUrlEncoder().withoutPadding();
        String none = e.encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes()) + "."
                + e.encodeToString("{\"sub\":\"1\",\"role\":\"admin\",\"exp\":99999999999}".getBytes()) + ".";
        assertTrue(jwt.parse(none).isEmpty());
    }

    @Test
    void rejectsExpiredAndForeignSignature() {
        assertTrue(service(SECRET, 0).parse(service(SECRET, 0).issue(1, Role.BUYER)).isEmpty());
        String other = service("another-secret-another-secret-123456", 1).issue(1, Role.ADMIN);
        assertTrue(service(SECRET, 1).parse(other).isEmpty());
    }

    @Test
    void rejectsGarbage() {
        JwtService jwt = service(SECRET, 1);
        assertTrue(jwt.parse(null).isEmpty());
        assertTrue(jwt.parse("a.b").isEmpty());
        assertTrue(jwt.parse("a.b.c").isEmpty());
        assertTrue(jwt.parse("x".repeat(5000)).isEmpty());
    }

    @Test
    void refusesShortSecret() {
        assertThrows(IllegalStateException.class, () -> service("too-short", 1));
    }
}
