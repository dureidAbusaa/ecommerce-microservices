package com.ecommerce.order.application.model;

import java.util.UUID;

public record InventoryReservationResult(UUID reservationId, UUID inventoryId, UUID orderId,
                                         int quantity, ReservationState status) {
}
