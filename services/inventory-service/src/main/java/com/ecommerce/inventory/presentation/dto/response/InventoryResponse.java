package com.ecommerce.inventory.presentation.dto.response;

import com.ecommerce.inventory.domain.model.Inventory;

import java.time.Instant;
import java.util.UUID;

public record InventoryResponse(UUID id, UUID productId, int availableQuantity, int reservedQuantity,
                                Instant updatedAt, long version) {
    public static InventoryResponse from(Inventory value) {
        return new InventoryResponse(value.getId(), value.getProductId(), value.getAvailableQuantity(),
                value.getReservedQuantity(), value.getUpdatedAt(), value.getVersion());
    }
}
