package com.ecommerce.inventory;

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
@EntityScan(basePackages = {"com.ecommerce.inventory.infrastructure.persistence.entity", "com.ecommerce.messaging"})
@EnableJpaRepositories(basePackages = {"com.ecommerce.inventory.infrastructure.persistence.repository", "com.ecommerce.messaging"})
@OpenAPIDefinition(info = @Info(title = "Inventory Service API", version = "2.0", description = "Independent Phase 2 stock reservation API"))
public class InventoryServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(InventoryServiceApplication.class, args);
	}

}
