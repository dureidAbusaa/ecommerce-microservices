package com.ecommerce.payment;

import com.ecommerce.messaging.idempotency.IdempotencyConflictException;
import com.ecommerce.payment.application.service.PaymentApplicationService;
import com.ecommerce.payment.domain.enums.PaymentMethod;
import com.ecommerce.payment.domain.enums.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PaymentIdempotencyTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl); r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword); r.add("eureka.client.enabled", () -> "false");
        r.add("spring.rabbitmq.listener.simple.auto-startup", () -> "false"); r.add("app.outbox.enabled", () -> "false");
    }
    @Autowired PaymentApplicationService service;

    @Test void sameOperationReturnsOriginalPaymentAndMismatchIsRejected() {
        UUID op = UUID.randomUUID(), order = UUID.randomUUID();
        var a = service.create(op, order, new BigDecimal("10.00"), "USD", PaymentMethod.MOCK, false);
        var b = service.create(op, order, new BigDecimal("10.00"), "USD", PaymentMethod.MOCK, false);
        assertEquals(a.getId(), b.getId());
        assertEquals(1, service.findByOrderId(order).size());
        assertThrows(IdempotencyConflictException.class,
                () -> service.create(op, order, new BigDecimal("11.00"), "USD", PaymentMethod.MOCK, false));
    }

    @Test void declinedOutcomeIsReplayedNotRetried() {
        UUID op = UUID.randomUUID(), order = UUID.randomUUID();
        assertEquals(PaymentStatus.FAILED, service.create(op, order, BigDecimal.TEN, "USD", PaymentMethod.MOCK, true).getStatus());
        assertEquals(PaymentStatus.FAILED, service.create(op, order, BigDecimal.TEN, "USD", PaymentMethod.MOCK, true).getStatus());
    }

    @Test void refundIsIdempotentAndOnlyForSuccessfulPayments() {
        UUID op = UUID.randomUUID(), order = UUID.randomUUID();
        service.create(op, order, BigDecimal.TEN, "USD", PaymentMethod.MOCK, false);
        assertEquals(PaymentStatus.REFUNDED, service.refundByOperation(op).getStatus());
        assertEquals(PaymentStatus.REFUNDED, service.refundByOperation(op).getStatus());
        UUID failedOp = UUID.randomUUID();
        service.create(failedOp, UUID.randomUUID(), BigDecimal.TEN, "USD", PaymentMethod.MOCK, true);
        assertThrows(RuntimeException.class, () -> service.refundByOperation(failedOp));
    }

    @Test void concurrentDuplicateRequestsCreateExactlyOnePayment() throws Exception {
        UUID op = UUID.randomUUID(), order = UUID.randomUUID();
        var pool = Executors.newFixedThreadPool(12);
        var futures = new ArrayList<Future<UUID>>();
        for (int i = 0; i < 24; i++)
            futures.add(pool.submit(() -> service.create(op, order, BigDecimal.TEN, "USD", PaymentMethod.MOCK, false).getId()));
        var ids = new HashSet<UUID>();
        for (var f : futures) ids.add(f.get(30, TimeUnit.SECONDS));
        pool.shutdown();
        assertEquals(1, ids.size());
        assertEquals(1, service.findByOrderId(order).size());
    }
}
