package com.ecommerce.payment;

import com.ecommerce.messaging.config.MessagingSupportConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.context.annotation.Import;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;

@SpringBootApplication
@EnableScheduling
@Import(MessagingSupportConfiguration.class)
@EntityScan(basePackages = {"com.ecommerce.payment.infrastructure.persistence.entity", "com.ecommerce.messaging"})
@EnableJpaRepositories(basePackages = {"com.ecommerce.payment.infrastructure.persistence.repository", "com.ecommerce.messaging"})
@OpenAPIDefinition(info = @Info(title = "Payment Service API", version = "2.0", description = "Deterministic mock payment API; never send real credentials"))
public class PaymentServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(PaymentServiceApplication.class, args);
	}

}
