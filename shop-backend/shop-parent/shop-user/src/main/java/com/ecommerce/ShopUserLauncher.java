package com.ecommerce;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 用户微服务启动类
 *
 * <p>注册到 nacos，网关按 /api/shop/user/** 路由进来。
 * 登录/注册成功后通过 RabbitMQ 把发券消息投递给优惠券服务（已替代原来的 OpenFeign 调用）。</p>
 */
@SpringBootApplication
@MapperScan("com.ecommerce.mapper")
public class ShopUserLauncher {
    public static void main(String[] args) {
        SpringApplication.run(ShopUserLauncher.class, args);
    }
}