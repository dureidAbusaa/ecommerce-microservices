package com.ecommerce.order;

import com.ecommerce.order.domain.model.*;
import com.ecommerce.order.domain.repository.OrderRepository;
import com.ecommerce.order.domain.repository.OrderWorkflowRepository;
import com.ecommerce.order.application.model.*;
import com.ecommerce.order.application.port.*;
import com.ecommerce.order.application.exception.*;
import com.ecommerce.order.domain.model.OrderWorkflow;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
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
import static org.junit.jupiter.api.Assertions.*;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class OrderPersistenceIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    static final WireMockServer HTTP = new WireMockServer(options().dynamicPort());
    static { HTTP.start(); }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl); r.add("spring.datasource.username", POSTGRES::getUsername); r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("spring.cloud.openfeign.client.config.inventoryServiceClient.url", HTTP::baseUrl);
        r.add("spring.cloud.openfeign.client.config.paymentServiceClient.url", HTTP::baseUrl);
        r.add("eureka.client.enabled", () -> "false");
        r.add("spring.rabbitmq.listener.simple.auto-startup", () -> "false");
        r.add("app.outbox.enabled", () -> "false");
        r.add("app.saga.recovery-delay-ms", () -> "3600000");
        r.add("spring.cloud.openfeign.client.config.default.read-timeout", () -> 1000);
    }
    @Autowired OrderRepository repository;
    @Autowired OrderWorkflowRepository workflowRepository;
    @Autowired InventoryGateway inventoryGateway;
    @Autowired PaymentGateway paymentGateway;

    @BeforeEach void resetHttp() { HTTP.resetAll(); }
    @AfterAll static void stopHttp() { HTTP.stop(); }
    @Test void migrationAndAggregateRoundTripWork() {
        var order = Order.create(UUID.randomUUID(), List.of(OrderItem.create(UUID.randomUUID(), 2, new BigDecimal("4.25"))));
        repository.save(order);
        var loaded = repository.findById(order.getId()).orElseThrow();
        assertEquals(order.getId(), loaded.getId()); assertEquals(order.getCreatedAt(), loaded.getCreatedAt());
        assertEquals(new BigDecimal("8.50"), loaded.getTotalAmount()); assertEquals(order.getItems().getFirst().getId(), loaded.getItems().getFirst().getId());
        var workflow = OrderWorkflow.create(order.getId(), com.ecommerce.order.domain.enums.WorkflowMode.SYNCHRONOUS, "USD", "MOCK", false);
        workflow.beginReservations();
        workflow.requestReservation(UUID.randomUUID(), order.getItems().getFirst().getProductId(), 2);
        var reloadedWorkflow = workflowRepository.save(workflow);
        assertEquals(1, reloadedWorkflow.getReservations().size());
        assertEquals(workflow.getProcessingStatus(), workflowRepository.findByOrderId(order.getId()).orElseThrow().getProcessingStatus());
    }

    @Test void feignAdaptersMapInventoryAndPaymentContracts() {
        UUID orderId = UUID.randomUUID(); UUID reservationId = UUID.randomUUID(); UUID paymentId = UUID.randomUUID();
        HTTP.stubFor(post(urlEqualTo("/api/inventory/reserve")).willReturn(okJson("""
                {"id":"%s","inventoryId":"%s","orderId":"%s","quantity":2,"status":"RESERVED","createdAt":"2026-01-01T00:00:00Z"}
                """.formatted(reservationId, UUID.randomUUID(), orderId))));
        HTTP.stubFor(post(urlEqualTo("/api/payments")).willReturn(aResponse().withStatus(201).withHeader("Content-Type", "application/json").withBody("""
                {"id":"%s","orderId":"%s","amount":10.00,"currency":"USD","status":"SUCCESS","paymentMethod":"MOCK","transactionReference":"mock","createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z"}
                """.formatted(paymentId, orderId))));

        var reservation = inventoryGateway.reserve(new ReserveInventoryCommand(UUID.randomUUID(), UUID.randomUUID(), orderId, 2));
        var payment = paymentGateway.process(new ProcessPaymentCommand(UUID.randomUUID(), orderId, new BigDecimal("10.00"), "USD", PaymentMethod.MOCK, false));

        assertEquals(reservationId, reservation.reservationId()); assertEquals(ReservationState.RESERVED, reservation.status());
        assertEquals(paymentId, payment.paymentId()); assertEquals(PaymentState.SUCCESS, payment.status());
        HTTP.verify(1, postRequestedFor(urlEqualTo("/api/inventory/reserve")));
        HTTP.verify(1, postRequestedFor(urlEqualTo("/api/payments")));
    }

    @Test void feignAdapterTranslatesBusinessRejectionAndTimeout() {
        HTTP.stubFor(post(urlEqualTo("/api/inventory/reserve")).willReturn(aResponse().withStatus(409)));
        assertThrows(InventoryRejectedException.class, () -> inventoryGateway.reserve(
                new ReserveInventoryCommand(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 99)));

        HTTP.resetAll();
        HTTP.stubFor(post(urlEqualTo("/api/payments")).willReturn(okJson("{}").withFixedDelay(1500)));
        assertThrows(RemoteOperationTimeoutException.class, () -> paymentGateway.process(
                new ProcessPaymentCommand(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, "USD", PaymentMethod.MOCK, false)));
    }
}
