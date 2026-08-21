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
 * RabbitMQ 交换机/队列声明（订单链路，声明式创建）
 *
 * <pre>
 * exchange.direct.order（direct 交换机）
 *   ├─ routingKey=order.create  → queue.order.create    （消费：shop-product 异步扣库存/确认订单）
 *   ├─ routingKey=order.timeout → queue.order.timeout   （消费：shop-order 超时关单，消息来自延迟队列死信）
 *   └─ routingKey=order.restock → queue.order.restock   （消费：shop-product 回补库存）
 *
 * exchange.direct.order.delay（延迟队列：30 分钟 TTL，消息过期成死信进 order.timeout）
 *   └─ routingKey=order.delay → queue.order.delay
 *
 * exchange.direct.coupon（本服务只做生产者，队列声明幂等，消费在 shop-coupon）
 *   └─ routingKey=coupon.restore → queue.coupon.restore（消费：shop-coupon 还原优惠券）
 * </pre>
 */
@Configuration
public class RabbitConfig {

    /** direct 交换机：订单相关消息都走这里 */
    public static final String EXCHANGE = "exchange.direct.order";
    /** 下单成功 → 异步扣库存 */
    public static final String ROUTING_CREATE = "order.create";
    public static final String QUEUE_CREATE = "queue.order.create";

    /** 超时关单死信：30 分钟 TTL 消息过期后进入 */
    public static final String ROUTING_TIMEOUT = "order.timeout";
    public static final String QUEUE_TIMEOUT = "queue.order.timeout";

    /** 回补库存 */
    public static final String ROUTING_RESTOCK = "order.restock";
    public static final String QUEUE_RESTOCK = "queue.order.restock";

    /** 延迟队列 */
    public static final String EXCHANGE_DELAY = "exchange.direct.order.delay";
    public static final String ROUTING_DELAY = "order.delay";
    public static final String QUEUE_DELAY = "queue.order.delay";

    /** 优惠券还原（发往优惠券交换机） */
    public static final String COUPON_EXCHANGE = "exchange.direct.coupon";
    public static final String ROUTING_COUPON_RESTORE = "coupon.restore";
    public static final String QUEUE_COUPON_RESTORE = "queue.coupon.restore";

    /** 订单超时时间：30 分钟 */
    public static final long ORDER_TIMEOUT_MS = 30 * 60 * 1000L;

    // ============ exchange.direct.order ============

    @Bean
    public DirectExchange orderExchange() {
        return new DirectExchange(EXCHANGE);
    }

    @Bean
    public Queue orderCreateQueue() {
        return new Queue(QUEUE_CREATE);
    }

    @Bean
    public Binding orderCreateBinding() {
        return BindingBuilder.bind(orderCreateQueue()).to(orderExchange()).with(ROUTING_CREATE);
    }

    @Bean
    public Queue orderTimeoutQueue() {
        return new Queue(QUEUE_TIMEOUT);
    }

    @Bean
    public Binding orderTimeoutBinding() {
        return BindingBuilder.bind(orderTimeoutQueue()).to(orderExchange()).with(ROUTING_TIMEOUT);
    }

    @Bean
    public Queue orderRestockQueue() {
        return new Queue(QUEUE_RESTOCK);
    }

    @Bean
    public Binding orderRestockBinding() {
        return BindingBuilder.bind(orderRestockQueue()).to(orderExchange()).with(ROUTING_RESTOCK);
    }

    // ============ 延迟队列（30 分钟 TTL + 死信 → order.timeout） ============

    @Bean
    public DirectExchange orderDelayExchange() {
        return new DirectExchange(EXCHANGE_DELAY);
    }

    @Bean
    public Queue orderDelayQueue() {
        Map<String, Object> args = new HashMap<>();
        args.put("x-message-ttl", ORDER_TIMEOUT_MS);
        args.put("x-dead-letter-exchange", EXCHANGE);
        args.put("x-dead-letter-routing-key", ROUTING_TIMEOUT);
        return new Queue(QUEUE_DELAY, true, false, false, args);
    }

    @Bean
    public Binding orderDelayBinding() {
        return BindingBuilder.bind(orderDelayQueue()).to(orderDelayExchange()).with(ROUTING_DELAY);
    }

    // ============ 优惠券还原（生产者侧声明，与 shop-coupon 幂等） ============

    @Bean
    public DirectExchange couponExchange() {
        return new DirectExchange(COUPON_EXCHANGE);
    }

    @Bean
    public Queue couponRestoreQueue() {
        return new Queue(QUEUE_COUPON_RESTORE);
    }

    @Bean
    public Binding couponRestoreBinding() {
        return BindingBuilder.bind(couponRestoreQueue()).to(couponExchange()).with(ROUTING_COUPON_RESTORE);
    }
}
