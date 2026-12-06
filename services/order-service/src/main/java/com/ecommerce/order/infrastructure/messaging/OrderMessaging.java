package com.ecommerce.order.infrastructure.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.ecommerce.messaging.topology.Topology.*;

/** Declares the full topology (idempotent) so the order service can publish commands before participants start. */
@Configuration
public class OrderMessaging {
    @Bean DirectExchange inventoryCommandsExchange() { return ExchangeBuilder.directExchange(INVENTORY_COMMANDS).durable(true).build(); }
    @Bean DirectExchange paymentCommandsExchange() { return ExchangeBuilder.directExchange(PAYMENT_COMMANDS).durable(true).build(); }
    @Bean TopicExchange eventsExchange() { return ExchangeBuilder.topicExchange(EVENTS).durable(true).build(); }
    @Bean DirectExchange deadLetterExchange() { return ExchangeBuilder.directExchange(DLX).durable(true).build(); }

    @Bean Queue orderEventQueue() {
        return QueueBuilder.durable(ORDER_EVENT_QUEUE).deadLetterExchange(DLX).deadLetterRoutingKey(dlq(ORDER_EVENT_QUEUE)).build();
    }
    @Bean Queue orderEventDlq() { return QueueBuilder.durable(dlq(ORDER_EVENT_QUEUE)).build(); }
    @Bean Queue inventoryCommandQueue() {
        return QueueBuilder.durable(INVENTORY_COMMAND_QUEUE).deadLetterExchange(DLX).deadLetterRoutingKey(dlq(INVENTORY_COMMAND_QUEUE)).build();
    }
    @Bean Queue inventoryCommandDlq() { return QueueBuilder.durable(dlq(INVENTORY_COMMAND_QUEUE)).build(); }
    @Bean Queue paymentCommandQueue() {
        return QueueBuilder.durable(PAYMENT_COMMAND_QUEUE).deadLetterExchange(DLX).deadLetterRoutingKey(dlq(PAYMENT_COMMAND_QUEUE)).build();
    }
    @Bean Queue paymentCommandDlq() { return QueueBuilder.durable(dlq(PAYMENT_COMMAND_QUEUE)).build(); }

    @Bean Declarables orderBindings() {
        return new Declarables(
                BindingBuilder.bind(orderEventQueue()).to(eventsExchange()).with("inventory.*"),
                BindingBuilder.bind(orderEventQueue()).to(eventsExchange()).with("payment.*"),
                BindingBuilder.bind(orderEventDlq()).to(deadLetterExchange()).with(dlq(ORDER_EVENT_QUEUE)),
                BindingBuilder.bind(inventoryCommandQueue()).to(inventoryCommandsExchange()).with(RK_INVENTORY_RESERVE),
                BindingBuilder.bind(inventoryCommandQueue()).to(inventoryCommandsExchange()).with(RK_INVENTORY_COMMIT),
                BindingBuilder.bind(inventoryCommandQueue()).to(inventoryCommandsExchange()).with(RK_INVENTORY_RELEASE),
                BindingBuilder.bind(paymentCommandQueue()).to(paymentCommandsExchange()).with(RK_PAYMENT_PROCESS),
                BindingBuilder.bind(paymentCommandQueue()).to(paymentCommandsExchange()).with(RK_PAYMENT_REFUND),
                BindingBuilder.bind(inventoryCommandDlq()).to(deadLetterExchange()).with(dlq(INVENTORY_COMMAND_QUEUE)),
                BindingBuilder.bind(paymentCommandDlq()).to(deadLetterExchange()).with(dlq(PAYMENT_COMMAND_QUEUE)));
    }
}
