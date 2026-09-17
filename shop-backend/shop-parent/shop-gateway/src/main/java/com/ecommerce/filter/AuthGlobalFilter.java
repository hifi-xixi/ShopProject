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

    // 白名单：不需要登录就能访问（精确匹配）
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
            "/api/shop/coupon/center",
            // 商品/类目公开浏览：首页分页 + 商品全文搜索 + 类目树
            "/api/shop/product/page",
            "/api/shop/product/search",
            "/api/shop/category/tree",
            // 支付宝支付回调：不带登录态，必须放行（验签在订单服务内完成）
            "/api/shop/order/pay/notify",
            "/api/shop/order/pay/return",
            // 秒杀：活动列表免登录浏览（抢购/查订单仍需登录）
            "/api/shop/kill/activity/list"
    );

    // 前缀白名单：带路径参数的公开接口（如商品详情 /detail/{pid}、商品图 /img/{pid}）
    // 相似商品推荐也在这里：它挂在公开的商品详情页上，游客也要能看到「猜你喜欢」
    private static final List<String> WHITE_PREFIX_LIST = Arrays.asList(
            "/api/shop/product/detail/",
            "/api/shop/product/img/",
            "/api/shop/product/ai/recommend/"
    );

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        boolean whitelisted = WHITE_LIST.contains(path)
                || WHITE_PREFIX_LIST.stream().anyMatch(path::startsWith);

        String token = extractToken(request);

        // ① 白名单接口公开放行；若带了有效 token，仍把 uid/uname 注入请求头，
        //    让下游能按登录态展示个性化信息（如优惠券中心的"条件领取"状态）
        if (whitelisted) {
            if (token != null) {
                try {
                    Claims claims = jwtUtil.parseToken(token);
                    return chain.filter(exchange.mutate()
                            .request(injectUser(request, claims))
                            .build());
                } catch (Exception ignored) {
                    // token 无效就当匿名用户放行
                }
            }
            return chain.filter(exchange);
        }

        // ② 非白名单：必须带有效 token，否则 401
        try {
            Claims claims = jwtUtil.parseToken(token);
            return chain.filter(exchange.mutate()
                    .request(injectUser(request, claims))
                    .build());
        } catch (Exception e) {
            // 没带 / 无效 / 过期 → 401
            ServerHttpResponse response = exchange.getResponse();
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return response.setComplete();
        }
    }

    /**
     * 从 Authorization 头里取 token（Bearer xxx）
     */
    private String extractToken(ServerHttpRequest request) {
        List<String> auths = request.getHeaders().get("Authorization");
        if (auths != null && !auths.isEmpty() && auths.get(0).startsWith("Bearer ")) {
            return auths.get(0).substring(7);
        }
        return null;
    }

    /**
     * 剥掉客户端伪造的 userId/uname 头，把 token 里的真实用户信息塞进去再转发
     */
    private ServerHttpRequest injectUser(ServerHttpRequest request, Claims claims) {
        Long uid = claims.get("uid", Long.class);
        String uname = claims.get("uname", String.class);
        return request.mutate()
                .headers(h -> {
                    h.remove("userId");
                    h.remove("uname");
                })
                .header("userId", String.valueOf(uid))
                .header("uname", uname)
                .build();
    }

    // 数值越小越先执行，保证在路由转发之前就完成鉴权
    @Override
    public int getOrder() {
        return -100;
    }
}
