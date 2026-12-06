package com.ecommerce.payment;

import com.ecommerce.payment.domain.enums.PaymentMethod;
import com.ecommerce.payment.domain.model.Payment;
import com.ecommerce.payment.domain.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.math.BigDecimal;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PaymentPersistenceIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl); r.add("spring.datasource.username", POSTGRES::getUsername); r.add("spring.datasource.password", POSTGRES::getPassword);
    }
    @Autowired PaymentRepository repository;
    @Test void migrationAndReconstitutionWork() {
        var payment = Payment.create(UUID.randomUUID(), new BigDecimal("12.34"), "USD", PaymentMethod.MOCK);
        payment.markSuccessful("test-" + payment.getId()); repository.save(payment);
        var loaded = repository.findById(payment.getId()).orElseThrow();
        assertEquals(payment.getCreatedAt(), loaded.getCreatedAt()); assertEquals(payment.getStatus(), loaded.getStatus());
        assertEquals(payment.getTransactionReference(), loaded.getTransactionReference());
    }
}
