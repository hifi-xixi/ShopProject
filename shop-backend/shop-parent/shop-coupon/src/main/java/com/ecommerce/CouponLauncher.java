package com.ecommerce;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 优惠券微服务启动类
 *
 * <p>独立服务，注册到 nacos，网关按 /api/shop/coupon/** 路由进来。
 * 登录/注册服务通过 OpenFeign 调用本服务的内部发券接口。</p>
 */
@SpringBootApplication
@MapperScan("com.ecommerce.mapper")
public class CouponLauncher {
    public static void main(String[] args) {
        SpringApplication.run(CouponLauncher.class, args);
    }
}
