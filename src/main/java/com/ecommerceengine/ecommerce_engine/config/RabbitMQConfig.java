package com.ecommerceengine.ecommerce_engine.config;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * إعداد RabbitMQ مع Dead Letter Queue (DLQ).
 * DLQ تستقبل الرسائل التي فشلت بعد عدد محاولات معين،
 * لضمان عدم فقدان البيانات (NFR3).
 */
@Configuration
public class RabbitMQConfig {

    public static final String ORDER_QUEUE = "order.queue";
    public static final String ORDER_EXCHANGE = "order.exchange";
    public static final String ORDER_ROUTING_KEY = "order.created";

    // Dead Letter Exchange & Queue
    public static final String ORDER_DLQ = "order.dlq";
    public static final String ORDER_DLX = "order.dlx";
    public static final String ORDER_DLQ_ROUTING_KEY = "order.failed";

    @Bean
    public DirectExchange orderExchange() {
        return new DirectExchange(ORDER_EXCHANGE);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(ORDER_DLX);
    }

    /**
     * الـQueue الرئيسي مع إعدادات Dead Letter.
     * عند فشل الرسالة 3 مرات، تُرسل تلقائياً إلى DLQ.
     */
    @Bean
    public Queue orderQueue() {
        Map<String, Object> args = new HashMap<>();
        args.put("x-dead-letter-exchange", ORDER_DLX);
        args.put("x-dead-letter-routing-key", ORDER_DLQ_ROUTING_KEY);
        args.put("x-message-ttl", 300000); // 5 دقائق TTL للرسائل
        return new Queue(ORDER_QUEUE, true, false, false, args);
    }

    @Bean
    public Queue deadLetterQueue() {
        return new Queue(ORDER_DLQ, true);
    }

    @Bean
    public Binding orderBinding(Queue orderQueue, DirectExchange orderExchange) {
        return BindingBuilder.bind(orderQueue).to(orderExchange).with(ORDER_ROUTING_KEY);
    }

    @Bean
    public Binding deadLetterBinding(Queue deadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(ORDER_DLQ_ROUTING_KEY);
    }
}
