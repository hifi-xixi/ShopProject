package com.ecommerce.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * RabbitMQ 交换机/队列声明（秒杀链路，声明式创建）
 *
 * <pre>
 * exchange.direct.kill（direct 交换机）
 *   └─ routingKey=kill.timeout → queue.kill.timeout（消费：秒杀超时关单，消息来自延迟队列死信）
 *
 * exchange.direct.kill.delay（延迟队列：5 分钟 TTL，消息过期成死信进 kill.timeout）
 *   └─ routingKey=kill.delay → queue.kill.delay
 * </pre>
 *
 * <p>下单成功时把订单 id 投进延迟队列，5 分钟后超时消息进超时队列，
 * 由 {@code KillOrderTimeoutListener} 检查是否支付，未支付则关单 + 回补库存。</p>
 */
@Configuration
public class RabbitConfig {

    /** direct 交换机：秒杀相关消息都走这里 */
    public static final String EXCHANGE = "exchange.direct.kill";

    /** 超时关单死信：延迟队列消息过期后进入 */
    public static final String ROUTING_TIMEOUT = "kill.timeout";
    public static final String QUEUE_TIMEOUT = "queue.kill.timeout";

    /** 延迟队列 */
    public static final String EXCHANGE_DELAY = "exchange.direct.kill.delay";
    public static final String ROUTING_DELAY = "kill.delay";
    public static final String QUEUE_DELAY = "queue.kill.delay";

    /** 秒杀订单支付时限：5 分钟（短于普通订单的 30 分钟） */
    public static final long KILL_TIMEOUT_MS = 5 * 60 * 1000L;

    // ============ exchange.direct.kill ============

    @Bean
    public DirectExchange killExchange() {
        return new DirectExchange(EXCHANGE);
    }

    @Bean
    public Queue killTimeoutQueue() {
        return new Queue(QUEUE_TIMEOUT);
    }

    @Bean
    public Binding killTimeoutBinding() {
        return BindingBuilder.bind(killTimeoutQueue()).to(killExchange()).with(ROUTING_TIMEOUT);
    }

    // ============ 延迟队列（5 分钟 TTL + 死信 → kill.timeout） ============

    @Bean
    public DirectExchange killDelayExchange() {
        return new DirectExchange(EXCHANGE_DELAY);
    }

    @Bean
    public Queue killDelayQueue() {
        Map<String, Object> args = new HashMap<>();
        args.put("x-message-ttl", KILL_TIMEOUT_MS);
        args.put("x-dead-letter-exchange", EXCHANGE);
        args.put("x-dead-letter-routing-key", ROUTING_TIMEOUT);
        return new Queue(QUEUE_DELAY, true, false, false, args);
    }

    @Bean
    public Binding killDelayBinding() {
        return BindingBuilder.bind(killDelayQueue()).to(killDelayExchange()).with(ROUTING_DELAY);
    }
}
