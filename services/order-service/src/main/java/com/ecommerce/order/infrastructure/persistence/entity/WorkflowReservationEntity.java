package com.ecommerce.order.infrastructure.persistence.entity;

import com.ecommerce.order.domain.enums.WorkflowReservationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.util.UUID;

@Embeddable
public class WorkflowReservationEntity {
    @Column(name = "operation_id", nullable = false)
    private UUID operationId;
    @Column(name = "reservation_id")
    private UUID reservationId;
    @Column(name = "product_id", nullable = false)
    private UUID productId;
    @Column(nullable = false)
    private int quantity;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WorkflowReservationStatus status;
    @Column(name = "commit_operation_id")
    private UUID commitOperationId;
    @Column(name = "release_operation_id")
    private UUID releaseOperationId;

    protected WorkflowReservationEntity() { }

    public WorkflowReservationEntity(UUID operationId, UUID reservationId, UUID productId, int quantity,
                                     WorkflowReservationStatus status, UUID commitOperationId, UUID releaseOperationId) {
        this.operationId = operationId; this.reservationId = reservationId; this.productId = productId;
        this.quantity = quantity; this.status = status; this.commitOperationId = commitOperationId;
        this.releaseOperationId = releaseOperationId;
    }

    public UUID getOperationId() { return operationId; }
    public UUID getReservationId() { return reservationId; }
    public UUID getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public WorkflowReservationStatus getStatus() { return status; }
    public UUID getCommitOperationId() { return commitOperationId; }
    public UUID getReleaseOperationId() { return releaseOperationId; }
}
