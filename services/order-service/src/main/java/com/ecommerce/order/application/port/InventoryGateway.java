package com.ecommerce.order.application.port;

import com.ecommerce.order.application.model.InventoryReservationResult;
import com.ecommerce.order.application.model.ReserveInventoryCommand;

import java.util.UUID;

public interface InventoryGateway {
    InventoryReservationResult reserve(ReserveInventoryCommand command);
    InventoryReservationResult release(UUID reservationId);
    InventoryReservationResult commit(UUID reservationId);
    InventoryReservationResult getReservation(UUID reservationId);
    /** Synchronous reconciliation query by reserve operation ID; empty when inventory has no such reservation. */
    java.util.Optional<InventoryReservationResult> findByOperation(UUID operationId);
}
