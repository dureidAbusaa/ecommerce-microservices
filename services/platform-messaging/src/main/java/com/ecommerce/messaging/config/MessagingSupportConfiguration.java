package com.ecommerce.messaging.config;

import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
@ComponentScan(basePackages = "com.ecommerce.messaging")
public class MessagingSupportConfiguration {
    @Bean
    MessageConverter amqpMessageConverter() {
        return new JacksonJsonMessageConverter("com.ecommerce.*");
    }

    @Bean
    TransactionTemplate messagingTransactionTemplate(PlatformTransactionManager manager) {
        return new TransactionTemplate(manager);
    }
}
