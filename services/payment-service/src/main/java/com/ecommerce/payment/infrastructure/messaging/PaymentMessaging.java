package com.ecommerce.payment.infrastructure.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.ecommerce.messaging.topology.Topology.*;

@Configuration
public class PaymentMessaging {
    @Bean DirectExchange paymentCommandsExchange() { return ExchangeBuilder.directExchange(PAYMENT_COMMANDS).durable(true).build(); }
    @Bean TopicExchange eventsExchange() { return ExchangeBuilder.topicExchange(EVENTS).durable(true).build(); }
    @Bean DirectExchange deadLetterExchange() { return ExchangeBuilder.directExchange(DLX).durable(true).build(); }

    @Bean Queue paymentCommandQueue() {
        return QueueBuilder.durable(PAYMENT_COMMAND_QUEUE).deadLetterExchange(DLX).deadLetterRoutingKey(dlq(PAYMENT_COMMAND_QUEUE)).build();
    }
    @Bean Queue paymentCommandDlq() { return QueueBuilder.durable(dlq(PAYMENT_COMMAND_QUEUE)).build(); }

    @Bean Declarables paymentBindings() {
        return new Declarables(
                BindingBuilder.bind(paymentCommandQueue()).to(paymentCommandsExchange()).with(RK_PAYMENT_PROCESS),
                BindingBuilder.bind(paymentCommandQueue()).to(paymentCommandsExchange()).with(RK_PAYMENT_REFUND),
                BindingBuilder.bind(paymentCommandDlq()).to(deadLetterExchange()).with(dlq(PAYMENT_COMMAND_QUEUE)));
    }
}
