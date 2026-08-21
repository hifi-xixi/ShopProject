package com.ecommerce.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 交换机/队列声明（消费端）
 *
 * <p>与上游 shop-user / shop-order 声明同一套拓扑（声明是幂等的，谁先启动都行）：
 * <pre>
 * exchange.direct.coupon（direct 交换机）
 *   ├─ routingKey=coupon.login    → queue.coupon.login    （记录连续登录/发奖励券）
 *   ├─ routingKey=coupon.register → queue.coupon.register （发新人券）
 *   └─ routingKey=coupon.restore  → queue.coupon.restore  （订单取消/超时后还原已用券）
 * </pre></p>
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "exchange.direct.coupon";
    public static final String ROUTING_LOGIN = "coupon.login";
    public static final String ROUTING_REGISTER = "coupon.register";
    public static final String QUEUE_LOGIN = "queue.coupon.login";
    public static final String QUEUE_REGISTER = "queue.coupon.register";

    /** 还原优惠券（订单取消/超时关单后） */
    public static final String ROUTING_RESTORE = "coupon.restore";
    public static final String QUEUE_RESTORE = "queue.coupon.restore";

    @Bean
    public DirectExchange couponExchange() {
        return new DirectExchange(EXCHANGE);
    }

    @Bean
    public Queue couponLoginQueue() {
        return new Queue(QUEUE_LOGIN);
    }

    @Bean
    public Queue couponRegisterQueue() {
        return new Queue(QUEUE_REGISTER);
    }

    @Bean
    public Queue couponRestoreQueue() {
        return new Queue(QUEUE_RESTORE);
    }

    @Bean
    public Binding couponLoginBinding() {
        return BindingBuilder.bind(couponLoginQueue()).to(couponExchange()).with(ROUTING_LOGIN);
    }

    @Bean
    public Binding couponRegisterBinding() {
        return BindingBuilder.bind(couponRegisterQueue()).to(couponExchange()).with(ROUTING_REGISTER);
    }

    @Bean
    public Binding couponRestoreBinding() {
        return BindingBuilder.bind(couponRestoreQueue()).to(couponExchange()).with(ROUTING_RESTORE);
    }
}
