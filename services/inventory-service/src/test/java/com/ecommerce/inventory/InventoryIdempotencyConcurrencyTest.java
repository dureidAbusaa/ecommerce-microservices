package com.ecommerce.inventory;

import com.ecommerce.inventory.application.service.InventoryApplicationService;
import com.ecommerce.inventory.application.service.InventoryApplicationService.ReserveOutcome;
import com.ecommerce.inventory.domain.enums.ReservationStatus;
import com.ecommerce.messaging.idempotency.IdempotencyConflictException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class InventoryIdempotencyConcurrencyTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl); r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword); r.add("eureka.client.enabled", () -> "false");
        r.add("spring.rabbitmq.listener.simple.auto-startup", () -> "false"); r.add("app.outbox.enabled", () -> "false");
    }
    @Autowired InventoryApplicationService service;

    @Test void repeatedReserveWithSameOperationIsAppliedOnce() {
        UUID product = UUID.randomUUID(), order = UUID.randomUUID(), op = UUID.randomUUID();
        service.create(product, 10);
        var first = (ReserveOutcome.Reserved) service.reserve(op, product, order, 3);
        var second = (ReserveOutcome.Reserved) service.reserve(op, product, order, 3);
        assertEquals(first.reservation().getId(), second.reservation().getId());
        assertEquals(7, service.findByProductId(product).getAvailableQuantity());
        assertEquals(3, service.findByProductId(product).getReservedQuantity());
        assertThrows(IdempotencyConflictException.class, () -> service.reserve(op, product, order, 4));
    }

    @Test void rejectionIsStableEvenIfStockAppearsLater() {
        UUID product = UUID.randomUUID(), order = UUID.randomUUID(), op = UUID.randomUUID();
        service.create(product, 1);
        assertInstanceOf(ReserveOutcome.Rejected.class, service.reserve(op, product, order, 5));
        service.restock(product, 100);
        assertInstanceOf(ReserveOutcome.Rejected.class, service.reserve(op, product, order, 5));
        assertEquals(101, service.findByProductId(product).getAvailableQuantity());
    }

    @Test void releaseBeforeReserveTombstonesTheOperation() {
        UUID product = UUID.randomUUID(), order = UUID.randomUUID(), op = UUID.randomUUID();
        service.create(product, 5);
        assertTrue(service.releaseByOperation(op).isEmpty());
        assertInstanceOf(ReserveOutcome.Rejected.class, service.reserve(op, product, order, 2));
        assertEquals(5, service.findByProductId(product).getAvailableQuantity());
    }

    @Test void commitAndReleaseAreIdempotentAndMutuallyExclusive() {
        UUID product = UUID.randomUUID(), order = UUID.randomUUID(), op = UUID.randomUUID();
        service.create(product, 5);
        service.reserve(op, product, order, 2);
        assertEquals(ReservationStatus.COMMITTED, service.commitByOperation(op).getStatus());
        assertEquals(ReservationStatus.COMMITTED, service.commitByOperation(op).getStatus());
        assertThrows(RuntimeException.class, () -> service.releaseByOperation(op));
        assertEquals(3, service.findByProductId(product).getAvailableQuantity());
        assertEquals(0, service.findByProductId(product).getReservedQuantity());
    }

    @Test void concurrentReservationsNeverOversellAndDuplicatesCollapse() throws Exception {
        UUID product = UUID.randomUUID();
        service.create(product, 10);
        var pool = Executors.newFixedThreadPool(16);
        var ops = new ArrayList<UUID>();
        for (int i = 0; i < 30; i++) ops.add(UUID.randomUUID());
        var futures = new ArrayList<Future<ReserveOutcome>>();
        for (UUID op : ops) { UUID order = UUID.randomUUID(); for (int dup = 0; dup < 2; dup++)  // each operation submitted twice
            futures.add(pool.submit(() -> service.reserve(op, product, order, 1))); }
        long reserved = 0;
        for (var f : futures) if (f.get(30, TimeUnit.SECONDS) instanceof ReserveOutcome.Reserved) reserved++;
        pool.shutdown();
        var inventory = service.findByProductId(product);
        assertEquals(10, inventory.getReservedQuantity());
        assertEquals(0, inventory.getAvailableQuantity());
        assertEquals(20, reserved);                                          // 10 winners x 2 identical submissions
    }
}
