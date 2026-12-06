package com.ecommerce.inventory.domain.model;

import com.ecommerce.inventory.domain.enums.ReservationStatus;
import com.ecommerce.inventory.domain.exception.DomainValidationException;
import com.ecommerce.inventory.domain.exception.InvalidReservationStateException;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
public class Reservation {
    private final UUID id;
    private final UUID operationId;
    private final UUID inventoryId;
    private final UUID orderId;
    private final int quantity;
    private ReservationStatus status;
    private final Instant createdAt;

    private Reservation(UUID id, UUID operationId, UUID inventoryId, UUID orderId, int quantity,
                        ReservationStatus status, Instant createdAt) {
        if (id == null || operationId == null || inventoryId == null || orderId == null)
            throw new DomainValidationException("Reservation IDs are required");
        if (quantity <= 0) throw new DomainValidationException("Reservation quantity must be greater than zero");
        if (status == null || createdAt == null)
            throw new DomainValidationException("Reservation status and creation time are required");
        this.id = id;
        this.operationId = operationId;
        this.inventoryId = inventoryId;
        this.orderId = orderId;
        this.quantity = quantity;
        this.status = status;
        this.createdAt = createdAt;
    }

    public static Reservation create(UUID inventoryId, UUID orderId, int quantity) {
        UUID id = UUID.randomUUID();
        return new Reservation(id, id, inventoryId, orderId, quantity, ReservationStatus.RESERVED, Instant.now());
    }

    public static Reservation create(UUID operationId, UUID inventoryId, UUID orderId, int quantity) {
        return new Reservation(UUID.randomUUID(), operationId, inventoryId, orderId, quantity,
                ReservationStatus.RESERVED, Instant.now());
    }

    public static Reservation reconstitute(UUID id, UUID operationId, UUID inventoryId, UUID orderId, int quantity,
                                           ReservationStatus status, Instant createdAt) {
        return new Reservation(id, operationId, inventoryId, orderId, quantity, status, createdAt);
    }

    public void release() {
        ensureReserved("release");
        status = ReservationStatus.RELEASED;
    }

    public void commit() {
        ensureReserved("commit");
        status = ReservationStatus.COMMITTED;
    }

    private void ensureReserved(String action) {
        if (status != ReservationStatus.RESERVED)
            throw new InvalidReservationStateException("Only reserved stock can be " + action + "ed; current status is " + status);
    }


}
