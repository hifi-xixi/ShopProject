package com.ecommerce.filter;

import com.ecommerce.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthGlobalFilterTest {

    private JwtUtil jwtUtil;
    private AuthGlobalFilter filter;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "0123456789abcdef0123456789abcdef");
        ReflectionTestUtils.setField(jwtUtil, "expire", 60_000L);
        jwtUtil.afterPropertiesSet();
        filter = new AuthGlobalFilter();
        ReflectionTestUtils.setField(filter, "jwtUtil", jwtUtil);
    }

    private boolean passesThrough(MockServerWebExchange exchange) {
        AtomicBoolean called = new AtomicBoolean(false);
        filter.filter(exchange, ignored -> {
            called.set(true);
            return Mono.empty();
        }).block();
        return called.get();
    }

    @Test
    void rejectsProtectedEndpointWithoutToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/shop/order/list").build());

        assertFalse(passesThrough(exchange));
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void allowsWhitelistedEndpointWithoutToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/shop/user/login").build());

        assertTrue(passesThrough(exchange));
        assertNull(exchange.getResponse().getStatusCode());
    }

    @Test
    void rejectsInvalidToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/shop/order/list")
                        .header("Authorization", "Bearer not-a-valid-token")
                        .build());

        assertFalse(passesThrough(exchange));
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void injectsAuthenticatedUserAndStripsForgedHeaders() {
        String token = jwtUtil.createToken(42L, "alice");
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/shop/order/list")
                        .header("Authorization", "Bearer " + token)
                        .header("userId", "999")
                        .header("uname", "mallory")
                        .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, forwardedExchange -> {
            forwarded.set(forwardedExchange);
            return Mono.empty();
        }).block();

        assertNotNull(forwarded.get());
        assertEquals("42", forwarded.get().getRequest().getHeaders().getFirst("userId"));
        assertEquals("alice", forwarded.get().getRequest().getHeaders().getFirst("uname"));
        assertNull(exchange.getResponse().getStatusCode());
    }
}
