package com.ecommerce.order.domain.model;

import com.ecommerce.order.domain.enums.OrderStatus;
import com.ecommerce.order.domain.exception.DomainValidationException;
import com.ecommerce.order.domain.exception.InvalidOrderStateException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OrderTest {
    @Test void createsPendingOrderAndCalculatesTotal() {
        var order = Order.create(UUID.randomUUID(), List.of(
                OrderItem.create(UUID.randomUUID(), 2, new BigDecimal("10.50")),
                OrderItem.create(UUID.randomUUID(), 1, new BigDecimal("2.00"))));
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertEquals(new BigDecimal("23.00"), order.getTotalAmount());
    }

    @Test void rejectsEmptyOrderAndInvalidItem() {
        assertThrows(DomainValidationException.class, () -> Order.create(UUID.randomUUID(), List.of()));
        assertThrows(DomainValidationException.class,
                () -> OrderItem.create(UUID.randomUUID(), 0, BigDecimal.ONE));
        assertThrows(DomainValidationException.class,
                () -> OrderItem.create(UUID.randomUUID(), 1, new BigDecimal("-0.01")));
    }

    @Test void protectsTransitionsAndReconstitutesExactly() {
        var id = UUID.randomUUID();
        var createdAt = Instant.parse("2025-01-01T00:00:00Z");
        var order = Order.reconstitute(id, UUID.randomUUID(),
                List.of(OrderItem.create(UUID.randomUUID(), 1, BigDecimal.ONE)), OrderStatus.CONFIRMED, createdAt);
        assertEquals(id, order.getId());
        assertEquals(createdAt, order.getCreatedAt());
        assertThrows(InvalidOrderStateException.class, order::cancel);
        assertThrows(InvalidOrderStateException.class, order::confirm);
    }
}
