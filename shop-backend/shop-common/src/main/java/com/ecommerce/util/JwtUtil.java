package com.ecommerce.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil implements InitializingBean {

    // 密钥和有效期不写死，从配置文件读（两个服务配同一个 secret）
    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.expire}")
    private long expire; // 单位：毫秒

    /**
     * Fail fast at startup when the secret is missing or too short, instead of
     * failing on the first login/authorization request.
     */
    @Override
    public void afterPropertiesSet() {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "jwt.secret 未配置或长度不足 32 字节，请通过环境变量 JWT_SECRET 配置");
        }
        if (expire <= 0) {
            throw new IllegalStateException("jwt.expire 必须大于 0");
        }
    }

    // HS256 算法要求密钥至少 32 字节
    private SecretKey key() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    // 签发 token：把用户信息塞进 payload
    // jti：每个 token 唯一的 id。登录/刷新时后端把 jti 存 redis，改密/退出时删掉即可立即作废该 token
    public String createToken(Long uid, String uname) {
        Date now = new Date();
        return Jwts.builder()
                .claim("uid", uid)          // 自定义字段：用户id
                .claim("uname", uname)      // 自定义字段：用户名
                .issuedAt(now)              // 签发时间
                .expiration(new Date(now.getTime() + expire)) // 过期时间
                .signWith(key())            // 用密钥签名，防止篡改
                .compact();                 // 生成字符串
    }

    // 解析 token：签名对 + 没过期就返回里面的数据，否则抛异常
    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(key())                       // 拿同一个密钥验签
                .build()
                .parseSignedClaims(token)                 // 验签名、验过期
                .getPayload();                           // 取出 payload（uid、uname…）
    }
}
