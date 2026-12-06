package com.ecommerce.inventory.presentation.dto.response;

import com.ecommerce.inventory.domain.enums.ReservationStatus;
import com.ecommerce.inventory.domain.model.Reservation;
import java.time.Instant;
import java.util.UUID;

public record ReservationResponse(UUID id, UUID operationId, UUID inventoryId, UUID orderId, int quantity,
                                  ReservationStatus status, Instant createdAt) {
    public static ReservationResponse from(Reservation value) {
        return new ReservationResponse(value.getId(), value.getOperationId(), value.getInventoryId(), value.getOrderId(),
                value.getQuantity(), value.getStatus(), value.getCreatedAt());
    }
}
