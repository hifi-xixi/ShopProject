package com.ecommerce;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 秒杀微服务启动类
 *
 * <p>独立服务，注册到 nacos，网关按 /api/shop/kill/** 路由进来。
 * 秒杀 = 独立活动 + 独立库存 + 独立订单：Redis 预热库存 + Lua 原子防超卖，
 * 下单即入延迟队列（5 分钟 TTL）监控超时未支付，超时关单并回补库存。
 * 定时任务（预热/活动结束）与本地消息表重发依赖 {@code @EnableScheduling}。</p>
 */
@SpringBootApplication
@MapperScan("com.ecommerce.mapper")
@EnableScheduling
public class KillLauncher {
    public static void main(String[] args) {
        SpringApplication.run(KillLauncher.class, args);
    }
}
