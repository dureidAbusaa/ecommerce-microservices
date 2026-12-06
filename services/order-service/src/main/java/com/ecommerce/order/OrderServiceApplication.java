package com.ecommerce.order;

import com.ecommerce.messaging.config.MessagingSupportConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.context.annotation.Import;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication
@EnableFeignClients
@EnableScheduling
@Import(MessagingSupportConfiguration.class)
@EntityScan(basePackages = {"com.ecommerce.order.infrastructure.persistence.entity", "com.ecommerce.messaging"})
@EnableJpaRepositories(basePackages = {"com.ecommerce.order.infrastructure.persistence.repository", "com.ecommerce.messaging"})
@OpenAPIDefinition(info = @Info(title = "Order Service API", version = "4.0", description = "Discovery-backed purchase workflow orchestrator"))
public class OrderServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(OrderServiceApplication.class, args);
	}

}
