package com.ecommerce;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 商品微服务启动类
 *
 * <p>独立服务，注册到 nacos，网关按 /api/shop/product/**、/api/shop/category/**、/api/shop/car/** 路由进来。
 * 商品热点计算、购物车定时同步到数据库，都依赖 {@code @EnableScheduling}。</p>
 *
 * <p>{@code @EnableFeignClients} 是本模块新增的：智能客服要查顾客订单，
 * 需要同步调用 shop-order（此前服务间只有 RabbitMQ 异步单向通信）。</p>
 */
@SpringBootApplication
@MapperScan("com.ecommerce.mapper")
@EnableScheduling
@EnableFeignClients(basePackages = "com.ecommerce.ai.feign")
public class ProductLauncher {
    public static void main(String[] args) {
        SpringApplication.run(ProductLauncher.class, args);
    }
}
