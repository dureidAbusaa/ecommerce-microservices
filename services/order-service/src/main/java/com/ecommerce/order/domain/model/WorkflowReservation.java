package com.ecommerce.order.domain.model;

import com.ecommerce.order.domain.enums.WorkflowReservationStatus;
import com.ecommerce.order.domain.exception.DomainValidationException;

import java.util.UUID;

/** operationId identifies the reserve operation end to end; reservationId is known only once inventory confirms. */
public record WorkflowReservation(UUID operationId, UUID reservationId, UUID productId, int quantity,
                                  WorkflowReservationStatus status, UUID commitOperationId, UUID releaseOperationId) {
    public WorkflowReservation {
        if (operationId == null || productId == null) throw new DomainValidationException("Workflow reservation IDs are required");
        if (quantity <= 0) throw new DomainValidationException("Workflow reservation quantity must be positive");
        if (status == null) throw new DomainValidationException("Workflow reservation status is required");
    }

    public WorkflowReservation withStatus(WorkflowReservationStatus value) {
        return new WorkflowReservation(operationId, reservationId, productId, quantity, value, commitOperationId, releaseOperationId);
    }
    public WorkflowReservation withReservationId(UUID value) {
        return new WorkflowReservation(operationId, value == null ? reservationId : value, productId, quantity, status, commitOperationId, releaseOperationId);
    }
    public WorkflowReservation requestCommit() {
        return new WorkflowReservation(operationId, reservationId, productId, quantity, WorkflowReservationStatus.COMMIT_REQUESTED,
                commitOperationId == null ? UUID.randomUUID() : commitOperationId, releaseOperationId);
    }
    public WorkflowReservation requestRelease() {
        return new WorkflowReservation(operationId, reservationId, productId, quantity, WorkflowReservationStatus.RELEASE_REQUESTED,
                commitOperationId, releaseOperationId == null ? UUID.randomUUID() : releaseOperationId);
    }
}
