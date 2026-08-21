package com.ecommerce.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 交换机/队列声明（声明式创建）
 *
 * <p>上游（shop-user）登录/注册成功后，把 uid 以消息形式投递给优惠券服务：
 * <pre>
 * exchange.direct.coupon（direct 交换机）
 *   ├─ routingKey=coupon.login    → queue.coupon.login    （消费：记录连续登录）
 *   └─ routingKey=coupon.register → queue.coupon.register （消费：发新人券）
 * </pre>
 * 声明是幂等的：下游 shop-coupon 里也会声明同一套拓扑，谁先启动都行。</p>
 */
@Configuration
public class RabbitConfig {

    /** direct 交换机：优惠券相关消息都走这里 */
    public static final String EXCHANGE = "exchange.direct.coupon";
    /** 登录成功 → 记录/发放连续登录奖励 */
    public static final String ROUTING_LOGIN = "coupon.login";
    /** 注册成功 → 自动发放新人券 */
    public static final String ROUTING_REGISTER = "coupon.register";
    public static final String QUEUE_LOGIN = "queue.coupon.login";
    public static final String QUEUE_REGISTER = "queue.coupon.register";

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
    public Binding couponLoginBinding() {
        return BindingBuilder.bind(couponLoginQueue()).to(couponExchange()).with(ROUTING_LOGIN);
    }

    @Bean
    public Binding couponRegisterBinding() {
        return BindingBuilder.bind(couponRegisterQueue()).to(couponExchange()).with(ROUTING_REGISTER);
    }
}
