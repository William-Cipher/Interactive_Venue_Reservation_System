package com.civrs.security;

import io.jsonwebtoken.ExpiredJwtException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {
    private static final String SECRET = "unit-test-secret-key-at-least-32-bytes-long-0123456789abcdef";

    @Test
    void tokenRoundTripsUserId() {
        JwtService service = new JwtService(SECRET, 7200);
        String token = service.createToken(1024L, List.of("USER"));
        assertEquals(1024L, service.parseUserId(token));
        assertEquals(7200, service.getExpireSeconds());
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService issuer = new JwtService(SECRET, -10);
        String token = issuer.createToken(7L, List.of("USER"));
        assertThrows(ExpiredJwtException.class, () -> issuer.parseUserId(token));
    }

    @Test
    void rejectsWeakSecret() {
        assertThrows(IllegalArgumentException.class, () -> new JwtService("short", 60));
    }
}
