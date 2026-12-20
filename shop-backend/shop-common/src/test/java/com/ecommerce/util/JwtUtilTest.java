package com.ecommerce.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtUtilTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", SECRET);
        ReflectionTestUtils.setField(jwtUtil, "expire", 60_000L);
        jwtUtil.afterPropertiesSet();
    }

    @Test
    void createsAndParsesToken() {
        String token = jwtUtil.createToken(42L, "alice");

        Claims claims = jwtUtil.parseToken(token);

        assertEquals(42L, ((Number) claims.get("uid")).longValue());
        assertEquals("alice", claims.get("uname", String.class));
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() {
        String token = jwtUtil.createToken(1L, "bob");
        JwtUtil other = new JwtUtil();
        ReflectionTestUtils.setField(other, "secret", "fedcba9876543210fedcba9876543210");
        ReflectionTestUtils.setField(other, "expire", 60_000L);

        assertThrows(JwtException.class, () -> other.parseToken(token));
    }

    @Test
    void rejectsExpiredToken() {
        ReflectionTestUtils.setField(jwtUtil, "expire", -1_000L);
        String token = jwtUtil.createToken(1L, "bob");

        assertThrows(ExpiredJwtException.class, () -> jwtUtil.parseToken(token));
    }

    @Test
    void failsFastWhenSecretIsMissingOrTooShort() {
        JwtUtil shortSecret = new JwtUtil();
        ReflectionTestUtils.setField(shortSecret, "secret", "too-short");
        ReflectionTestUtils.setField(shortSecret, "expire", 60_000L);
        assertThrows(IllegalStateException.class, shortSecret::afterPropertiesSet);

        JwtUtil zeroExpire = new JwtUtil();
        ReflectionTestUtils.setField(zeroExpire, "secret", SECRET);
        ReflectionTestUtils.setField(zeroExpire, "expire", 0L);
        assertThrows(IllegalStateException.class, zeroExpire::afterPropertiesSet);
    }
}
