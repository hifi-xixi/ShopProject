package com.ecommerce.filter;

import com.ecommerce.util.JwtUtil;
import io.jsonwebtoken.Claims;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.List;

@Component
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    @Autowired
    private JwtUtil jwtUtil;

    // 白名单：不需要登录就能访问
    // 注意：全局过滤器在 StripPrefix 之前执行，看到的是带 /api 的完整路径
    private static final List<String> WHITE_LIST = Arrays.asList(
            "/api/shop/user/login",
            "/api/shop/user/register",
            "/api/shop/user/verify",
            "/api/shop/user/sendMail",
            "/api/shop/user/refresh",
            "/api/shop/user/logout",
            // 忘记密码：发重置验证码 + 重置密码，都无需登录
            "/api/shop/user/sendResetCode",
            "/api/shop/user/forgotPassword",
            // 优惠券中心：免登录浏览可领取的券（领取/我的优惠券仍需登录）
            "/api/shop/coupon/center"
    );

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        // ① 白名单直接放行（登录/注册/验证码/刷新都不用 token）
        if (WHITE_LIST.contains(path)) {
            return chain.filter(exchange);
        }

        // ② 从 Authorization 头里拿 token：Bearer xxx
        String token = null;
        List<String> auths = request.getHeaders().get("Authorization");
        if (auths != null && !auths.isEmpty() && auths.get(0).startsWith("Bearer ")) {
            token = auths.get(0).substring(7);
        }

        // ③ 验签 + 验过期
        try {
            Claims claims = jwtUtil.parseToken(token);
            Long uid = claims.get("uid", Long.class);
            String uname = claims.get("uname", String.class);

            // ④ 关键安全点：剥掉客户端伪造的 userId/uname 头，塞真实的，再转发
            ServerHttpRequest newRequest = request.mutate()
                    .headers(h -> {
                        h.remove("userId");
                        h.remove("uname");
                    })
                    .header("userId", String.valueOf(uid))
                    .header("uname", uname)
                    .build();

            return chain.filter(exchange.mutate().request(newRequest).build());
        } catch (Exception e) {
            // ⑤ 没带 / 无效 / 过期 → 401
            ServerHttpResponse response = exchange.getResponse();
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return response.setComplete();
        }
    }

    // 数值越小越先执行，保证在路由转发之前就完成鉴权
    @Override
    public int getOrder() {
        return -100;
    }
}
