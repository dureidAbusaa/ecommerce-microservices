package com.ecommerce.inventory.domain.model;

import com.ecommerce.inventory.domain.exception.DomainValidationException;
import com.ecommerce.inventory.domain.exception.InsufficientStockException;
import com.ecommerce.inventory.domain.exception.InvalidReservationStateException;
import com.ecommerce.inventory.domain.enums.ReservationStatus;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
public class Inventory {
    private final UUID id;
    private final UUID productId;
    private int availableQuantity;
    private int reservedQuantity;
    private Instant updatedAt;
    private final long version;

    private Inventory(UUID id, UUID productId, int availableQuantity, int reservedQuantity,
                      Instant updatedAt, long version) {
        if (id == null || productId == null)
            throw new DomainValidationException("Inventory and product IDs are required");
        if (availableQuantity < 0 || reservedQuantity < 0)
            throw new DomainValidationException("Inventory quantities must not be negative");
        if (updatedAt == null) throw new DomainValidationException("Inventory update time is required");
        if (version < 0) throw new DomainValidationException("Inventory version must not be negative");
        this.id = id;
        this.productId = productId;
        this.availableQuantity = availableQuantity;
        this.reservedQuantity = reservedQuantity;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    public static Inventory create(UUID productId, int initialQuantity) {
        return new Inventory(UUID.randomUUID(), productId, initialQuantity, 0, Instant.now(), 0);
    }

    public static Inventory reconstitute(UUID id, UUID productId, int availableQuantity,
                                         int reservedQuantity, Instant updatedAt, long version) {
        return new Inventory(id, productId, availableQuantity, reservedQuantity, updatedAt, version);
    }

    public Reservation reserve(UUID orderId, int quantity) {
        return reserve(UUID.randomUUID(), orderId, quantity);
    }

    public Reservation reserve(UUID operationId, UUID orderId, int quantity) {
        if (operationId == null) throw new DomainValidationException("Operation ID is required");
        if (orderId == null) throw new DomainValidationException("Order ID is required");
        requirePositive(quantity);
        if (quantity > availableQuantity) throw new InsufficientStockException(quantity, availableQuantity);
        availableQuantity -= quantity;
        reservedQuantity += quantity;
        touch();
        return Reservation.create(operationId, id, orderId, quantity);
    }

    public void release(Reservation reservation) {
        verifyReservation(reservation);
        reservation.release();
        reservedQuantity -= reservation.getQuantity();
        availableQuantity += reservation.getQuantity();
        touch();
    }

    public void commit(Reservation reservation) {
        verifyReservation(reservation);
        reservation.commit();
        reservedQuantity -= reservation.getQuantity();
        touch();
    }

    public void restock(int quantity) {
        requirePositive(quantity);
        availableQuantity += quantity;
        touch();
    }

    private void verifyReservation(Reservation reservation) {
        if (reservation == null || !id.equals(reservation.getInventoryId()))
            throw new DomainValidationException("Reservation does not belong to this inventory");
        if (reservation.getStatus() != ReservationStatus.RESERVED)
            throw new InvalidReservationStateException("Only reserved stock can change state; current status is " + reservation.getStatus());
        if (reservation.getQuantity() > reservedQuantity)
            throw new DomainValidationException("Reserved quantity is inconsistent");
    }

    private void requirePositive(int quantity) {
        if (quantity <= 0) throw new DomainValidationException("Quantity must be greater than zero");
    }

    private void touch() {
        updatedAt = Instant.now();
    }

}
