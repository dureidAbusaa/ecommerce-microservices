package com.ecommerce.order.infrastructure.persistence.entity;

import com.ecommerce.order.domain.enums.*;
import com.ecommerce.order.domain.model.OrderWorkflow;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "order_workflows")
public class OrderWorkflowEntity {
    @Id
    @Column(name = "order_id")
    private UUID orderId;
    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false, length = 40)
    private OrderProcessingStatus processingStatus;
    @Column(name = "payment_id")
    private UUID paymentId;
    @Column(name = "last_outcome", length = 255)
    private String lastOutcome;
    @Column(name = "failure_details", length = 1000)
    private String failureDetails;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(name = "saga_id", nullable = false)
    private UUID sagaId;
    @Enumerated(EnumType.STRING)
    @Column(name = "saga_status", nullable = false, length = 40)
    private SagaStatus sagaStatus;
    @Column(name = "current_step", nullable = false, length = 80)
    private String currentStep;
    @Column(name = "correlation_id")
    private UUID correlationId;
    @Column(name = "payment_operation_id")
    private UUID paymentOperationId;
    @Column(name = "refund_operation_id")
    private UUID refundOperationId;
    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;
    @Column(name = "next_retry_at")
    private Instant nextRetryAt;
    @Version
    @Column(nullable = false)
    private long version;
    @Enumerated(EnumType.STRING)
    @Column(name = "workflow_mode", nullable = false, length = 20)
    private WorkflowMode workflowMode;
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_state", nullable = false, length = 20)
    private WorkflowPaymentState paymentState;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(name = "payment_method", nullable = false, length = 20)
    private String paymentMethod;
    @Column(name = "simulate_payment_failure", nullable = false)
    private boolean simulatePaymentFailure;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_workflow_reservations", joinColumns = @JoinColumn(name = "order_id"))
    private List<WorkflowReservationEntity> reservations = new ArrayList<>();

    protected OrderWorkflowEntity() { }

    public OrderWorkflowEntity(OrderWorkflow.Snapshot s, List<WorkflowReservationEntity> reservations) {
        orderId = s.orderId(); processingStatus = s.processingStatus(); paymentId = s.paymentId();
        lastOutcome = trim(s.lastOutcome(), 255); failureDetails = trim(s.failureDetails(), 1000); updatedAt = s.updatedAt();
        sagaId = s.sagaId(); sagaStatus = s.sagaStatus(); currentStep = s.processingStatus().name();
        paymentOperationId = s.paymentOperationId(); refundOperationId = s.refundOperationId();
        attemptCount = s.attemptCount(); nextRetryAt = s.nextRetryAt(); version = s.version();
        workflowMode = s.mode(); paymentState = s.paymentState(); currency = s.currency();
        paymentMethod = s.paymentMethod(); simulatePaymentFailure = s.simulatePaymentFailure(); correlationId = s.correlationId();
        this.reservations = new ArrayList<>(reservations);
    }

    private static String trim(String value, int max) { return value == null || value.length() <= max ? value : value.substring(0, max); }

    public UUID getOrderId() { return orderId; }
    public OrderProcessingStatus getProcessingStatus() { return processingStatus; }
    public UUID getPaymentId() { return paymentId; }
    public String getLastOutcome() { return lastOutcome; }
    public String getFailureDetails() { return failureDetails; }
    public Instant getUpdatedAt() { return updatedAt; }
    public UUID getSagaId() { return sagaId; }
    public UUID getCorrelationId() { return correlationId; }
    public SagaStatus getSagaStatus() { return sagaStatus; }
    public UUID getPaymentOperationId() { return paymentOperationId; }
    public UUID getRefundOperationId() { return refundOperationId; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getNextRetryAt() { return nextRetryAt; }
    public long getVersion() { return version; }
    public WorkflowMode getWorkflowMode() { return workflowMode; }
    public WorkflowPaymentState getPaymentState() { return paymentState; }
    public String getCurrency() { return currency; }
    public String getPaymentMethod() { return paymentMethod; }
    public boolean isSimulatePaymentFailure() { return simulatePaymentFailure; }
    public List<WorkflowReservationEntity> getReservations() { return reservations; }
}
