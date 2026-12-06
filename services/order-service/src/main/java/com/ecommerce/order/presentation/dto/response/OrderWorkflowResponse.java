package com.ecommerce.order.presentation.dto.response;

import com.ecommerce.order.domain.enums.*;
import com.ecommerce.order.domain.model.OrderWorkflow;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderWorkflowResponse(OrderProcessingStatus processingStatus, SagaStatus sagaStatus, WorkflowMode mode,
                                    UUID sagaId, WorkflowPaymentState paymentState, UUID paymentId,
                                    List<WorkflowReservationResponse> reservations,
                                    String lastOutcome, String failureDetails, int recoveryAttempts,
                                    Instant nextRetryAt, Instant updatedAt) {
    public static OrderWorkflowResponse from(OrderWorkflow workflow) {
        if (workflow == null) return null;
        var reservations = workflow.getReservations().stream()
                .map(value -> new WorkflowReservationResponse(value.operationId(), value.reservationId(), value.productId(),
                        value.quantity(), value.status()))
                .toList();
        return new OrderWorkflowResponse(workflow.getProcessingStatus(), workflow.getSagaStatus(), workflow.getMode(),
                workflow.getSagaId(), workflow.getPaymentState(), workflow.getPaymentId(), reservations,
                workflow.getLastOutcome(), workflow.getFailureDetails(), workflow.getAttemptCount(),
                workflow.getNextRetryAt(), workflow.getUpdatedAt());
    }
}
