package com.ecommerce.order.application.model;

import com.ecommerce.order.domain.model.OrderWorkflow;
import com.ecommerce.order.domain.model.SagaAction;

import java.util.List;
import java.util.UUID;

/**
 * An observed participant outcome, whether delivered as a RabbitMQ event or discovered by a synchronous
 * reconciliation query. Both paths funnel through {@link #applyTo} so there is a single set of saga transitions.
 */
public sealed interface SagaEvent {
    List<SagaAction> applyTo(OrderWorkflow workflow);

    record InventoryReserved(UUID reserveOperationId, UUID reservationId) implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onInventoryReserved(reserveOperationId, reservationId); }
    }
    record InventoryRejected(UUID reserveOperationId, String reason) implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onInventoryRejected(reserveOperationId, reason); }
    }
    record InventoryCommitted(UUID reserveOperationId) implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onInventoryCommitted(reserveOperationId); }
    }
    record InventoryCommitFailed(UUID reserveOperationId, String reason) implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onInventoryCommitFailed(reserveOperationId, reason); }
    }
    record InventoryReleased(UUID reserveOperationId) implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onInventoryReleased(reserveOperationId); }
    }
    record InventoryReleaseFailed(UUID reserveOperationId, String reason) implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onInventoryReleaseFailed(reserveOperationId, reason); }
    }
    record PaymentSucceeded(UUID paymentId) implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onPaymentSucceeded(paymentId); }
    }
    record PaymentFailed(UUID paymentId, String reason) implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onPaymentFailed(paymentId, reason); }
    }
    record PaymentRefunded() implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onPaymentRefunded(); }
    }
    record PaymentRefundFailed(String reason) implements SagaEvent {
        public List<SagaAction> applyTo(OrderWorkflow w) { return w.onPaymentRefundFailed(reason); }
    }
}
