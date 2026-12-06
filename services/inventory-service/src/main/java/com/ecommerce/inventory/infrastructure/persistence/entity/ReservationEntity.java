package com.ecommerce.inventory.infrastructure.persistence.entity;

import com.ecommerce.inventory.domain.enums.ReservationStatus;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reservations")
public class ReservationEntity {
    @Id
    private UUID id;
    @Column(name = "operation_id", nullable = false, unique = true)
    private UUID operationId;
    @Column(name = "inventory_id", nullable = false)
    private UUID inventoryId;
    @Column(name = "order_id", nullable = false)
    private UUID orderId;
    @Column(nullable = false)
    private int quantity;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReservationEntity() {
    }

    public ReservationEntity(UUID id, UUID operationId, UUID inventoryId, UUID orderId, int quantity,
                             ReservationStatus status, Instant createdAt) {
        this.id = id;
        this.operationId = operationId;
        this.inventoryId = inventoryId;
        this.orderId = orderId;
        this.quantity = quantity;
        this.status = status;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOperationId() {
        return operationId;
    }

    public UUID getInventoryId() {
        return inventoryId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public int getQuantity() {
        return quantity;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
