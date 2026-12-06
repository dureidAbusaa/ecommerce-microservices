package com.ecommerce.order.domain.model;

import com.ecommerce.order.domain.enums.*;
import com.ecommerce.order.domain.exception.DomainValidationException;
import com.ecommerce.order.domain.model.SagaAction.*;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

import static com.ecommerce.order.domain.enums.WorkflowReservationStatus.*;

/**
 * Persistent workflow / saga state of one order. Pure domain logic: every transition is idempotent (a repeated
 * or late event is a no-op) and returns the side effects the coordinator must perform atomically with the state change.
 * The synchronous flow drives the simple checkpoint methods; the asynchronous saga uses the on* methods.
 */
public class OrderWorkflow {
    public record Snapshot(UUID orderId, OrderProcessingStatus processingStatus, UUID paymentId,
                           List<WorkflowReservation> reservations, String lastOutcome, String failureDetails,
                           Instant updatedAt, UUID sagaId, SagaStatus sagaStatus, UUID paymentOperationId,
                           UUID refundOperationId, int attemptCount, Instant nextRetryAt, long version,
                           WorkflowMode mode, WorkflowPaymentState paymentState, String currency,
                           String paymentMethod, boolean simulatePaymentFailure, UUID correlationId) { }

    private final UUID orderId;
    private final UUID sagaId;
    private final UUID correlationId;
    private final WorkflowMode mode;
    private final UUID paymentOperationId;
    private final UUID refundOperationId;
    private final String currency;
    private final String paymentMethod;
    private final boolean simulatePaymentFailure;
    private final long version;
    private OrderProcessingStatus processingStatus;
    private SagaStatus sagaStatus;
    private WorkflowPaymentState paymentState;
    private UUID paymentId;
    private final List<WorkflowReservation> reservations;
    private String lastOutcome;
    private String failureDetails;
    private Instant updatedAt;
    private int attemptCount;
    private Instant nextRetryAt;

    private OrderWorkflow(Snapshot s) {
        if (s.orderId() == null || s.processingStatus() == null || s.reservations() == null || s.updatedAt() == null
                || s.sagaId() == null || s.sagaStatus() == null || s.mode() == null || s.paymentState() == null)
            throw new DomainValidationException("Workflow identity, status, reservations, and update time are required");
        orderId = s.orderId(); sagaId = s.sagaId(); mode = s.mode(); paymentOperationId = s.paymentOperationId();
        refundOperationId = s.refundOperationId(); currency = s.currency(); paymentMethod = s.paymentMethod();
        simulatePaymentFailure = s.simulatePaymentFailure(); version = s.version();
        correlationId = s.correlationId() != null ? s.correlationId() : s.sagaId();
        processingStatus = s.processingStatus(); sagaStatus = s.sagaStatus(); paymentState = s.paymentState();
        paymentId = s.paymentId(); reservations = new ArrayList<>(s.reservations()); lastOutcome = s.lastOutcome();
        failureDetails = s.failureDetails(); updatedAt = s.updatedAt(); attemptCount = s.attemptCount(); nextRetryAt = s.nextRetryAt();
    }

    public static OrderWorkflow create(UUID orderId, WorkflowMode mode, String currency, String paymentMethod,
                                       boolean simulatePaymentFailure) {
        return create(orderId, mode, currency, paymentMethod, simulatePaymentFailure, null);
    }

    /** correlationId (null = use the saga id) is persisted so recovery and retries keep the original trace identity. */
    public static OrderWorkflow create(UUID orderId, WorkflowMode mode, String currency, String paymentMethod,
                                       boolean simulatePaymentFailure, UUID correlationId) {
        return new OrderWorkflow(new Snapshot(orderId, OrderProcessingStatus.ORDER_CREATED, null, List.of(),
                "Pending order persisted", null, Instant.now(), UUID.randomUUID(), SagaStatus.IN_PROGRESS,
                UUID.randomUUID(), UUID.randomUUID(), 0, null, 0, mode, WorkflowPaymentState.NONE,
                currency, paymentMethod, simulatePaymentFailure, correlationId));
    }

    public static OrderWorkflow reconstitute(Snapshot snapshot) { return new OrderWorkflow(snapshot); }

    public Snapshot snapshot() {
        return new Snapshot(orderId, processingStatus, paymentId, List.copyOf(reservations), lastOutcome, failureDetails,
                updatedAt, sagaId, sagaStatus, paymentOperationId, refundOperationId, attemptCount, nextRetryAt, version,
                mode, paymentState, currency, paymentMethod, simulatePaymentFailure, correlationId);
    }

    // ------------------------------------------------------------------ asynchronous saga

    public List<SagaAction> startAsync(Map<UUID, Integer> quantitiesByProduct) {
        requireMode(WorkflowMode.ASYNCHRONOUS);
        var actions = new ArrayList<SagaAction>();
        quantitiesByProduct.forEach((product, quantity) -> {
            var op = UUID.randomUUID();
            reservations.add(new WorkflowReservation(op, null, product, quantity, REQUESTED, null, null));
            actions.add(new ReserveInventory(op, product, quantity));
        });
        move(OrderProcessingStatus.RESERVING_INVENTORY, SagaStatus.IN_PROGRESS, "Inventory reservation requested", null);
        return actions;
    }

    public List<SagaAction> onInventoryReserved(UUID reserveOp, UUID reservationId) {
        var r = find(reserveOp);
        if (r == null || r.status() != REQUESTED || sagaStatus != SagaStatus.IN_PROGRESS) {
            if (r != null && r.reservationId() == null && reservationId != null) replace(r.withReservationId(reservationId));
            return List.of();
        }
        replace(r.withReservationId(reservationId).withStatus(RESERVED));
        progress("Inventory reserved for product " + r.productId());
        if (reservations.stream().anyMatch(x -> x.status() != RESERVED)) return List.of();
        move(OrderProcessingStatus.PROCESSING_PAYMENT, SagaStatus.IN_PROGRESS, "All inventory reserved; payment requested", null);
        paymentState = WorkflowPaymentState.REQUESTED;
        return List.of(new ProcessPayment(paymentOperationId));
    }

    public List<SagaAction> onInventoryRejected(UUID reserveOp, String reason) {
        var r = find(reserveOp);
        if (r == null || r.status() != REQUESTED) return List.of();
        replace(r.withStatus(REJECTED));
        if (sagaStatus != SagaStatus.IN_PROGRESS) return List.of();
        return compensate("Inventory unavailable: " + reason);
    }

    public List<SagaAction> onPaymentSucceeded(UUID id) {
        if (paymentState != WorkflowPaymentState.REQUESTED) return List.of();
        paymentId = id;
        paymentState = WorkflowPaymentState.SUCCEEDED;
        if (sagaStatus != SagaStatus.IN_PROGRESS) return compensate(failureDetails); // late success while compensating: refund
        move(OrderProcessingStatus.PAYMENT_SUCCESSFUL, SagaStatus.IN_PROGRESS, "Payment succeeded", null);
        move(OrderProcessingStatus.COMMITTING_INVENTORY, SagaStatus.IN_PROGRESS, "Inventory commit requested", null);
        return nextCommit();
    }

    public List<SagaAction> onPaymentFailed(UUID id, String reason) {
        if (paymentState != WorkflowPaymentState.REQUESTED) return List.of();
        paymentId = id;
        paymentState = WorkflowPaymentState.FAILED;
        if (sagaStatus != SagaStatus.IN_PROGRESS) return List.of();
        processingStatus = OrderProcessingStatus.PAYMENT_DECLINED;
        return compensate("Payment declined" + (reason == null ? "" : ": " + reason));
    }

    public List<SagaAction> onInventoryCommitted(UUID reserveOp) {
        var r = find(reserveOp);
        if (r == null || r.status() != COMMIT_REQUESTED) return List.of();
        replace(r.withStatus(COMMITTED));
        progress("Inventory committed for product " + r.productId());
        var next = nextCommit();
        if (!next.isEmpty()) return next;
        if (reservations.stream().allMatch(x -> x.status() == COMMITTED)) {
            move(OrderProcessingStatus.COMPLETED, SagaStatus.COMPLETED, "Order processing completed", null);
            return List.of(new ConfirmOrder(orderId));
        }
        return List.of();
    }

    public List<SagaAction> onInventoryCommitFailed(UUID reserveOp, String reason) {
        var r = find(reserveOp);
        if (r == null || r.status() != COMMIT_REQUESTED) return List.of();
        boolean anyCommitted = reservations.stream().anyMatch(x -> x.status() == COMMITTED);
        if (anyCommitted) {
            move(OrderProcessingStatus.COMMIT_INCOMPLETE, SagaStatus.MANUAL_INTERVENTION_REQUIRED,
                    "Inventory commit failed after partial commit", reason);
            return List.of();
        }
        return compensate("Inventory commit failed: " + reason);
    }

    public List<SagaAction> onInventoryReleased(UUID reserveOp) {
        var r = find(reserveOp);
        if (r == null || r.status() != RELEASE_REQUESTED) return List.of();
        replace(r.withStatus(RELEASED));
        return finishCompensationIfDone();
    }

    public List<SagaAction> onInventoryReleaseFailed(UUID reserveOp, String reason) {
        var r = find(reserveOp);
        if (r == null || r.status() != RELEASE_REQUESTED) return List.of();
        move(OrderProcessingStatus.COMPENSATION_FAILED, SagaStatus.MANUAL_INTERVENTION_REQUIRED,
                "Inventory release failed", reason);
        return List.of();
    }

    public List<SagaAction> onPaymentRefunded() {
        if (paymentState != WorkflowPaymentState.REFUND_REQUESTED) return List.of();
        paymentState = WorkflowPaymentState.REFUNDED;
        return finishCompensationIfDone();
    }

    public List<SagaAction> onPaymentRefundFailed(String reason) {
        if (paymentState != WorkflowPaymentState.REFUND_REQUESTED) return List.of();
        move(OrderProcessingStatus.COMPENSATION_FAILED, SagaStatus.MANUAL_INTERVENTION_REQUIRED, "Payment refund failed", reason);
        return List.of();
    }

    /** Commands to (re)send for every operation whose outcome is still unknown. Safe: all are idempotent downstream. */
    public List<SagaAction> pendingActions() {
        if (!sagaStatus.isActive()) return List.of();
        var actions = new ArrayList<SagaAction>();
        for (var r : reservations) {
            switch (r.status()) {
                case REQUESTED -> actions.add(new ReserveInventory(r.operationId(), r.productId(), r.quantity()));
                case RELEASE_REQUESTED -> actions.add(new ReleaseInventory(r.releaseOperationId(), r.operationId()));
                case COMMIT_REQUESTED -> actions.add(new CommitInventory(r.commitOperationId(), r.operationId()));
                default -> { }
            }
        }
        if (paymentState == WorkflowPaymentState.REQUESTED) actions.add(new ProcessPayment(paymentOperationId));
        if (paymentState == WorkflowPaymentState.REFUND_REQUESTED) actions.add(new RefundPayment(refundOperationId, paymentOperationId));
        return actions;
    }

    /** Records an unproductive recovery pass; escalates to manual intervention once attempts are exhausted. */
    public void recordRecoveryAttempt(int maxAttempts, Duration baseDelay) {
        attemptCount++;
        if (attemptCount >= maxAttempts) {
            move(OrderProcessingStatus.INCOMPLETE_UNKNOWN, SagaStatus.MANUAL_INTERVENTION_REQUIRED,
                    "Recovery attempts exhausted", "No definitive outcome from participants after " + attemptCount + " attempts");
            return;
        }
        long seconds = Math.min(300, baseDelay.toSeconds() * (1L << Math.min(attemptCount, 8)));
        nextRetryAt = Instant.now().plusSeconds(seconds);
        updatedAt = Instant.now();
    }

    private List<SagaAction> compensate(String reason) {
        move(OrderProcessingStatus.COMPENSATING, SagaStatus.COMPENSATING, "Compensation started", reason);
        var actions = new ArrayList<SagaAction>();
        for (var r : List.copyOf(reservations)) {
            if (r.status() == REQUESTED || r.status() == RESERVED || r.status() == COMMIT_REQUESTED) {
                var releasing = r.requestRelease();
                replace(releasing);
                actions.add(new ReleaseInventory(releasing.releaseOperationId(), r.operationId()));
            }
        }
        if (paymentState == WorkflowPaymentState.SUCCEEDED) {
            paymentState = WorkflowPaymentState.REFUND_REQUESTED;
            actions.add(new RefundPayment(refundOperationId, paymentOperationId));
        }
        actions.addAll(finishCompensationIfDone());
        return actions;
    }

    private List<SagaAction> finishCompensationIfDone() {
        if (sagaStatus != SagaStatus.COMPENSATING) return List.of();
        boolean inventoryDone = reservations.stream().allMatch(x -> x.status() == RELEASED || x.status() == REJECTED);
        boolean paymentDone = paymentState == WorkflowPaymentState.NONE || paymentState == WorkflowPaymentState.FAILED
                || paymentState == WorkflowPaymentState.REFUNDED;
        if (!inventoryDone || !paymentDone) { progress("Compensation step confirmed"); return List.of(); }
        String reason = failureDetails;
        move(OrderProcessingStatus.CANCELLED, SagaStatus.COMPENSATED, "Order cancelled after verified compensation", reason);
        return List.of(new CancelOrder(orderId, reason));
    }

    private List<SagaAction> nextCommit() {
        for (var r : List.copyOf(reservations)) {
            if (r.status() == RESERVED) {
                var committing = r.requestCommit();
                replace(committing);
                return List.of(new CommitInventory(committing.commitOperationId(), r.operationId()));
            }
            if (r.status() == COMMIT_REQUESTED) return List.of();
        }
        return List.of();
    }

    // ------------------------------------------------------------------ synchronous workflow checkpoints

    public void beginReservations() { transition(OrderProcessingStatus.RESERVING_INVENTORY, "Inventory reservation started", null); }
    public void requestReservation(UUID operationId, UUID productId, int quantity) {
        reservations.add(new WorkflowReservation(operationId, null, productId, quantity, REQUESTED, null, null));
        transition(OrderProcessingStatus.RESERVING_INVENTORY, "Inventory reservation requested", null);
    }
    public void reservationConfirmed(UUID operationId, UUID reservationId) {
        replace(require(operationId).withReservationId(reservationId).withStatus(RESERVED));
        transition(OrderProcessingStatus.RESERVING_INVENTORY, "Inventory reservation recorded", null);
    }
    public void reservationRejected(UUID operationId) { replace(require(operationId).withStatus(REJECTED)); updatedAt = Instant.now(); }
    public void inventoryReserved() { transition(OrderProcessingStatus.INVENTORY_RESERVED, "All inventory reserved", null); }
    public void beginPayment() { paymentState = WorkflowPaymentState.REQUESTED; transition(OrderProcessingStatus.PROCESSING_PAYMENT, "Payment request started", null); }
    public void paymentSucceeded(UUID id) { paymentId = requireId(id, "Payment ID"); paymentState = WorkflowPaymentState.SUCCEEDED; transition(OrderProcessingStatus.PAYMENT_SUCCESSFUL, "Payment succeeded", null); }
    public void paymentDeclined(UUID id) { paymentId = requireId(id, "Payment ID"); paymentState = WorkflowPaymentState.FAILED; transition(OrderProcessingStatus.PAYMENT_DECLINED, "Payment declined", null); }
    public void beginCommit() { transition(OrderProcessingStatus.COMMITTING_INVENTORY, "Inventory commit started", null); }
    public void markCommitted(UUID reservationId) { replace(requireByReservation(reservationId).withStatus(COMMITTED)); updatedAt = Instant.now(); }
    public void beginCompensation(String reason) { transition(OrderProcessingStatus.COMPENSATING, "Reservation release started", reason); }
    public void markReleased(UUID reservationId) { replace(requireByReservation(reservationId).withStatus(RELEASED)); updatedAt = Instant.now(); }
    public void completed() { transition(OrderProcessingStatus.COMPLETED, "Order processing completed", null); }
    public void cancelled(String reason) { transition(OrderProcessingStatus.CANCELLED, "Order cancelled after compensation", reason); }
    public void unknown(String step, String details) { transition(OrderProcessingStatus.INCOMPLETE_UNKNOWN, step + " outcome unknown", details); }
    public void commitIncomplete(String details) { transition(OrderProcessingStatus.COMMIT_INCOMPLETE, "Inventory commit incomplete", details); }
    public void compensationFailed(String details) { transition(OrderProcessingStatus.COMPENSATION_FAILED, "Compensation failed", details); }

    // ------------------------------------------------------------------ helpers

    private void transition(OrderProcessingStatus status, String outcome, String failure) {
        requireMode(WorkflowMode.SYNCHRONOUS);
        SagaStatus saga = switch (status) {
            case COMPLETED -> SagaStatus.COMPLETED;
            case CANCELLED -> SagaStatus.COMPENSATED;
            case COMPENSATING -> SagaStatus.COMPENSATING;
            case INCOMPLETE_UNKNOWN, COMMIT_INCOMPLETE -> SagaStatus.RECOVERY_REQUIRED;
            case COMPENSATION_FAILED -> SagaStatus.MANUAL_INTERVENTION_REQUIRED;
            default -> SagaStatus.IN_PROGRESS;
        };
        move(status, saga, outcome, failure);
    }

    private void move(OrderProcessingStatus status, SagaStatus saga, String outcome, String failure) {
        processingStatus = status; sagaStatus = saga; lastOutcome = outcome; failureDetails = failure;
        attemptCount = 0; nextRetryAt = null; updatedAt = Instant.now();
    }

    private void progress(String outcome) { lastOutcome = outcome; attemptCount = 0; nextRetryAt = null; updatedAt = Instant.now(); }

    private void requireMode(WorkflowMode expected) {
        if (mode != expected) throw new DomainValidationException("Workflow " + orderId + " is " + mode + " and cannot be driven as " + expected);
    }

    private WorkflowReservation find(UUID operationId) {
        return reservations.stream().filter(r -> r.operationId().equals(operationId)).findFirst().orElse(null);
    }
    private WorkflowReservation require(UUID operationId) {
        var r = find(operationId);
        if (r == null) throw new DomainValidationException("Unknown workflow reservation operation: " + operationId);
        return r;
    }
    private WorkflowReservation requireByReservation(UUID reservationId) {
        return reservations.stream().filter(r -> reservationId.equals(r.reservationId())).findFirst()
                .orElseThrow(() -> new DomainValidationException("Unknown workflow reservation: " + reservationId));
    }
    private void replace(WorkflowReservation value) {
        for (int i = 0; i < reservations.size(); i++)
            if (reservations.get(i).operationId().equals(value.operationId())) { reservations.set(i, value); return; }
        throw new DomainValidationException("Unknown workflow reservation operation: " + value.operationId());
    }
    private UUID requireId(UUID id, String name) {
        if (id == null) throw new DomainValidationException(name + " is required");
        return id;
    }

    public UUID getOrderId() { return orderId; }
    public UUID getSagaId() { return sagaId; }
    public UUID getCorrelationId() { return correlationId; }
    public WorkflowMode getMode() { return mode; }
    public SagaStatus getSagaStatus() { return sagaStatus; }
    public OrderProcessingStatus getProcessingStatus() { return processingStatus; }
    public WorkflowPaymentState getPaymentState() { return paymentState; }
    public UUID getPaymentId() { return paymentId; }
    public UUID getPaymentOperationId() { return paymentOperationId; }
    public UUID getRefundOperationId() { return refundOperationId; }
    public String getCurrency() { return currency; }
    public String getPaymentMethod() { return paymentMethod; }
    public boolean isSimulatePaymentFailure() { return simulatePaymentFailure; }
    public List<WorkflowReservation> getReservations() { return List.copyOf(reservations); }
    public String getLastOutcome() { return lastOutcome; }
    public String getFailureDetails() { return failureDetails; }
    public Instant getUpdatedAt() { return updatedAt; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getNextRetryAt() { return nextRetryAt; }
    public long getVersion() { return version; }
}
