package com.ecommerce.order.infrastructure.persistence.mapper;

import com.ecommerce.order.domain.model.OrderWorkflow;
import com.ecommerce.order.domain.model.WorkflowReservation;
import com.ecommerce.order.infrastructure.persistence.entity.OrderWorkflowEntity;
import com.ecommerce.order.infrastructure.persistence.entity.WorkflowReservationEntity;
import org.springframework.stereotype.Component;

@Component
public class OrderWorkflowPersistenceMapper {
    public OrderWorkflowEntity toEntity(OrderWorkflow value) {
        var snapshot = value.snapshot();
        var reservations = snapshot.reservations().stream()
                .map(item -> new WorkflowReservationEntity(item.operationId(), item.reservationId(), item.productId(),
                        item.quantity(), item.status(), item.commitOperationId(), item.releaseOperationId()))
                .toList();
        return new OrderWorkflowEntity(snapshot, reservations);
    }

    public OrderWorkflow toDomain(OrderWorkflowEntity e) {
        var reservations = e.getReservations().stream()
                .map(item -> new WorkflowReservation(item.getOperationId(), item.getReservationId(), item.getProductId(),
                        item.getQuantity(), item.getStatus(), item.getCommitOperationId(), item.getReleaseOperationId()))
                .toList();
        return OrderWorkflow.reconstitute(new OrderWorkflow.Snapshot(e.getOrderId(), e.getProcessingStatus(), e.getPaymentId(),
                reservations, e.getLastOutcome(), e.getFailureDetails(), e.getUpdatedAt(), e.getSagaId(), e.getSagaStatus(),
                e.getPaymentOperationId(), e.getRefundOperationId(), e.getAttemptCount(), e.getNextRetryAt(), e.getVersion(),
                e.getWorkflowMode(), e.getPaymentState(), e.getCurrency(), e.getPaymentMethod(), e.isSimulatePaymentFailure(), e.getCorrelationId()));
    }
}
