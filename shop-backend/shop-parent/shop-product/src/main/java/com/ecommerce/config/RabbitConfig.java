package com.ecommerce.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 交换机/队列声明（订单链路，消费端）
 *
 * <p>与上游 shop-order 声明同一套拓扑（声明是幂等的，谁先启动都行）：
 * <pre>
 * exchange.direct.order（direct 交换机）
 *   ├─ routingKey=order.create  → queue.order.create  （消费：异步扣库存/确认订单）
 *   └─ routingKey=order.restock → queue.order.restock （消费：订单取消后回补库存）
 * </pre></p>
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "exchange.direct.order";
    public static final String ROUTING_CREATE = "order.create";
    public static final String QUEUE_CREATE = "queue.order.create";

    /** 回补库存（订单取消/超时关单后） */
    public static final String ROUTING_RESTOCK = "order.restock";
    public static final String QUEUE_RESTOCK = "queue.order.restock";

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
    public Queue orderRestockQueue() {
        return new Queue(QUEUE_RESTOCK);
    }

    @Bean
    public Binding orderRestockBinding() {
        return BindingBuilder.bind(orderRestockQueue()).to(orderExchange()).with(ROUTING_RESTOCK);
    }
}
