package com.ecommerce;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 优惠券微服务启动类
 *
 * <p>独立服务，注册到 nacos，网关按 /api/shop/coupon/** 路由进来。
 * 登录/注册服务通过 RabbitMQ 投递"发券"消息（{@code queue.coupon.login/register}），
 * 由 {@code CouponMqListener} 消费后自动发券。
 * 定时清理过期优惠券需要 {@code @EnableScheduling}。</p>
 */
@SpringBootApplication
@MapperScan("com.ecommerce.mapper")
@EnableScheduling
public class CouponLauncher {
    public static void main(String[] args) {
        SpringApplication.run(CouponLauncher.class, args);
    }
}
