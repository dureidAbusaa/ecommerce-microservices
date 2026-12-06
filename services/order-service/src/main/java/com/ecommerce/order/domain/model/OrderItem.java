package com.ecommerce.order.domain.model;

import lombok.Getter;
import com.ecommerce.order.domain.exception.DomainValidationException;
import java.math.BigDecimal;
import java.util.UUID;

@Getter
public class OrderItem {

    private final UUID id;
    private final UUID productId;
    private final int quantity;
    private final BigDecimal unitPrice;

    private OrderItem(UUID id, UUID productId, int quantity, BigDecimal unitPrice) {

        if (id == null || productId == null) {
            throw new DomainValidationException("Order item and product IDs are required");
        }

        if (quantity <= 0) {
            throw new DomainValidationException("Quantity must be greater than zero");
        }

        if (unitPrice == null || unitPrice.signum() < 0) {
            throw new DomainValidationException("Unit price must not be negative");
        }

        this.id = id;
        this.productId = productId;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public static OrderItem create(UUID productId, int quantity, BigDecimal unitPrice) {
        return new OrderItem(UUID.randomUUID(), productId, quantity, unitPrice);
    }

    public static OrderItem reconstitute(UUID id, UUID productId, int quantity, BigDecimal unitPrice) {
        return new OrderItem(id, productId, quantity, unitPrice);
    }

    public BigDecimal calculateSubtotal() {
        return unitPrice.multiply(
                BigDecimal.valueOf(quantity)
        );
    }
}
