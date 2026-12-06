package com.ecommerce.inventory.infrastructure.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.ecommerce.messaging.topology.Topology.*;

@Configuration
public class InventoryMessaging {
    @Bean DirectExchange inventoryCommandsExchange() { return ExchangeBuilder.directExchange(INVENTORY_COMMANDS).durable(true).build(); }
    @Bean TopicExchange eventsExchange() { return ExchangeBuilder.topicExchange(EVENTS).durable(true).build(); }
    @Bean DirectExchange deadLetterExchange() { return ExchangeBuilder.directExchange(DLX).durable(true).build(); }

    @Bean Queue inventoryCommandQueue() {
        return QueueBuilder.durable(INVENTORY_COMMAND_QUEUE).deadLetterExchange(DLX).deadLetterRoutingKey(dlq(INVENTORY_COMMAND_QUEUE)).build();
    }
    @Bean Queue inventoryCommandDlq() { return QueueBuilder.durable(dlq(INVENTORY_COMMAND_QUEUE)).build(); }

    @Bean Declarables inventoryBindings() {
        return new Declarables(
                BindingBuilder.bind(inventoryCommandQueue()).to(inventoryCommandsExchange()).with(RK_INVENTORY_RESERVE),
                BindingBuilder.bind(inventoryCommandQueue()).to(inventoryCommandsExchange()).with(RK_INVENTORY_COMMIT),
                BindingBuilder.bind(inventoryCommandQueue()).to(inventoryCommandsExchange()).with(RK_INVENTORY_RELEASE),
                BindingBuilder.bind(inventoryCommandDlq()).to(deadLetterExchange()).with(dlq(INVENTORY_COMMAND_QUEUE)));
    }
}
