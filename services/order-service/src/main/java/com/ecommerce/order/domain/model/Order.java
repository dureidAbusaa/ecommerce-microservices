package com.ecommerce.order.domain.model;

import com.ecommerce.order.domain.enums.OrderStatus;
import com.ecommerce.order.domain.exception.DomainValidationException;
import com.ecommerce.order.domain.exception.InvalidOrderStateException;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
public class Order {

    private final UUID id;
    private final UUID customerId;
    private final List<OrderItem> items;
    private final Instant createdAt;

    private OrderStatus status;

    private Order(UUID id, UUID customerId, List<OrderItem> items, OrderStatus status, Instant createdAt) {
        if (id == null) {
            throw new DomainValidationException("Order ID is required");
        }
        if (customerId == null) {
            throw new DomainValidationException("Customer ID is required");
        }
        if (items == null || items.isEmpty()) {
            throw new DomainValidationException("Order must contain at least one item");
        }
        if (items.stream().anyMatch(item -> item == null)) {
            throw new DomainValidationException("Order items must not contain null values");
        }
        if (status == null || createdAt == null) {
            throw new DomainValidationException("Order status and creation time are required");
        }
        this.id = id;
        this.customerId = customerId;
        this.items = List.copyOf(items);
        this.status = status;
        this.createdAt = createdAt;
    }

    public static Order create(UUID customerId, List<OrderItem> items) {
        return new Order(UUID.randomUUID(), customerId, items, OrderStatus.PENDING, Instant.now());
    }

    public static Order reconstitute(UUID id, UUID customerId, List<OrderItem> items,
                                     OrderStatus status, Instant createdAt) {
        return new Order(id, customerId, items, status, createdAt);
    }

    public BigDecimal calculateTotalAmount() {
        return items.stream()
                .map(OrderItem::calculateSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getTotalAmount() {
        return calculateTotalAmount();
    }

    public void confirm() {
        if (status != OrderStatus.PENDING) {
            throw new InvalidOrderStateException("Only pending orders can be confirmed");
        }

        this.status = OrderStatus.CONFIRMED;
    }

    public void cancel() {
        if (status != OrderStatus.PENDING) {
            throw new InvalidOrderStateException("Only pending orders can be cancelled");
        }

        this.status = OrderStatus.CANCELLED;
    }
}
