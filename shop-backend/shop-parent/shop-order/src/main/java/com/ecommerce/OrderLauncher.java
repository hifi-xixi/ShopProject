package com.ecommerce;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 订单微服务启动类（上游 = 生产者）
 *
 * <p>独立服务，注册到 nacos，网关按 /api/shop/order/** 路由进来。
 * 下单接口只做"轻活"：落一条待处理订单 + 事务性发件箱投递 MQ 消息
 * 立即返回订单号；真正的扣库存由 shop-product 消费端异步完成（削峰填谷）。
 * 本地消息表重发、超时关单等定时/延迟逻辑依赖 {@code @EnableScheduling}。</p>
 */
@SpringBootApplication
@MapperScan("com.ecommerce.mapper")
@EnableScheduling
public class OrderLauncher {
    public static void main(String[] args) {
        SpringApplication.run(OrderLauncher.class, args);
    }
}
