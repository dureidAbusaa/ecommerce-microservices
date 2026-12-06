package com.ecommerce.order.domain.model;

import com.ecommerce.order.domain.enums.*;
import com.ecommerce.order.domain.model.SagaAction.*;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class OrderWorkflowSagaTest {
    final UUID orderId = UUID.randomUUID();
    final UUID productA = UUID.randomUUID();
    final UUID productB = UUID.randomUUID();

    OrderWorkflow started(Map<UUID, Integer> items, List<SagaAction> out) {
        var w = OrderWorkflow.create(orderId, WorkflowMode.ASYNCHRONOUS, "USD", "MOCK", false);
        out.addAll(w.startAsync(items));
        return w;
    }

    Map<UUID, Integer> two() { var m = new LinkedHashMap<UUID, Integer>(); m.put(productA, 1); m.put(productB, 2); return m; }

    @Test void happyPathConfirmsOnlyAfterPaymentAndAllCommits() {
        var start = new ArrayList<SagaAction>();
        var w = started(two(), start);
        assertEquals(2, start.size());
        var ops = start.stream().map(SagaAction::operationId).toList();

        assertTrue(w.onInventoryReserved(ops.get(0), UUID.randomUUID()).isEmpty());
        var payment = w.onInventoryReserved(ops.get(1), UUID.randomUUID());
        assertInstanceOf(ProcessPayment.class, payment.getFirst());
        assertEquals(WorkflowPaymentState.REQUESTED, w.getPaymentState());

        var commit1 = w.onPaymentSucceeded(UUID.randomUUID());
        assertEquals(1, commit1.size());                        // commits are sequential
        var commit2 = w.onInventoryCommitted(((CommitInventory) commit1.getFirst()).reserveOperationId());
        assertEquals(1, commit2.size());
        assertNotEquals(SagaStatus.COMPLETED, w.getSagaStatus());
        var done = w.onInventoryCommitted(((CommitInventory) commit2.getFirst()).reserveOperationId());
        assertInstanceOf(ConfirmOrder.class, done.getFirst());
        assertEquals(SagaStatus.COMPLETED, w.getSagaStatus());
        assertEquals(OrderProcessingStatus.COMPLETED, w.getProcessingStatus());
    }

    @Test void duplicateAndLateEventsAreNoOps() {
        var start = new ArrayList<SagaAction>();
        var w = started(Map.of(productA, 1), start);
        var op = start.getFirst().operationId();
        var rid = UUID.randomUUID();
        assertEquals(1, w.onInventoryReserved(op, rid).size());
        assertTrue(w.onInventoryReserved(op, rid).isEmpty());            // duplicate
        assertTrue(w.onInventoryRejected(op, "late").isEmpty());         // contradicting late reject ignored
        assertTrue(w.onInventoryCommitted(op).isEmpty());                // out of order
        assertEquals(WorkflowPaymentState.REQUESTED, w.getPaymentState());
    }

    @Test void rejectionReleasesOthersAndCancelsOnlyAfterVerifiedRelease() {
        var start = new ArrayList<SagaAction>();
        var w = started(two(), start);
        var a = start.get(0).operationId(); var b = start.get(1).operationId();
        w.onInventoryReserved(a, UUID.randomUUID());
        var actions = w.onInventoryRejected(b, "insufficient");
        assertEquals(1, actions.size());
        var release = assertInstanceOf(ReleaseInventory.class, actions.getFirst());
        assertEquals(a, release.reserveOperationId());
        assertEquals(SagaStatus.COMPENSATING, w.getSagaStatus());     // not cancelled yet
        var finish = w.onInventoryReleased(a);
        assertInstanceOf(CancelOrder.class, finish.getFirst());
        assertEquals(SagaStatus.COMPENSATED, w.getSagaStatus());
    }

    @Test void unknownReserveOutcomeIsReleasedByOperationBeforeCancellation() {
        var start = new ArrayList<SagaAction>();
        var w = started(two(), start);
        var a = start.get(0).operationId(); var b = start.get(1).operationId();
        var actions = w.onInventoryRejected(a, "insufficient");        // b's outcome is still unknown
        assertEquals(b, ((ReleaseInventory) actions.getFirst()).reserveOperationId());
        assertEquals(SagaStatus.COMPENSATING, w.getSagaStatus());
        assertTrue(w.onInventoryReserved(b, UUID.randomUUID()).isEmpty()); // late reserve must not resurrect the order
        assertInstanceOf(CancelOrder.class, w.onInventoryReleased(b).getFirst());
    }

    @Test void paymentDeclineCompensatesInventory() {
        var start = new ArrayList<SagaAction>();
        var w = started(Map.of(productA, 1), start);
        var op = start.getFirst().operationId();
        w.onInventoryReserved(op, UUID.randomUUID());
        var actions = w.onPaymentFailed(UUID.randomUUID(), "declined");
        assertInstanceOf(ReleaseInventory.class, actions.getFirst());
        assertEquals(WorkflowPaymentState.FAILED, w.getPaymentState());
        assertInstanceOf(CancelOrder.class, w.onInventoryReleased(op).getFirst());
    }

    @Test void commitFailureWithNothingCommittedRefundsAndReleasesBeforeCancelling() {
        var start = new ArrayList<SagaAction>();
        var w = started(Map.of(productA, 1), start);
        var op = start.getFirst().operationId();
        w.onInventoryReserved(op, UUID.randomUUID());
        w.onPaymentSucceeded(UUID.randomUUID());
        var actions = w.onInventoryCommitFailed(op, "gone");
        assertEquals(2, actions.size());
        assertTrue(actions.stream().anyMatch(a -> a instanceof RefundPayment));
        assertTrue(w.onInventoryReleased(op).isEmpty());                // refund still outstanding
        assertEquals(SagaStatus.COMPENSATING, w.getSagaStatus());
        assertInstanceOf(CancelOrder.class, w.onPaymentRefunded().getFirst());
    }

    @Test void commitFailureAfterPartialCommitNeedsManualIntervention() {
        var start = new ArrayList<SagaAction>();
        var w = started(two(), start);
        var a = start.get(0).operationId(); var b = start.get(1).operationId();
        w.onInventoryReserved(a, UUID.randomUUID()); w.onInventoryReserved(b, UUID.randomUUID());
        w.onPaymentSucceeded(UUID.randomUUID());
        w.onInventoryCommitted(a);
        assertTrue(w.onInventoryCommitFailed(b, "boom").isEmpty());
        assertEquals(SagaStatus.MANUAL_INTERVENTION_REQUIRED, w.getSagaStatus());
    }

    @Test void pendingActionsResendOnlyUnknownOutcomesWithStableOperationIds() {
        var start = new ArrayList<SagaAction>();
        var w = started(two(), start);
        w.onInventoryReserved(start.get(0).operationId(), UUID.randomUUID());
        var pending = w.pendingActions();
        assertEquals(1, pending.size());
        assertEquals(start.get(1).operationId(), pending.getFirst().operationId());
    }

    @Test void recoveryEscalatesAfterBoundedAttempts() {
        var w = started(Map.of(productA, 1), new ArrayList<>());
        for (int i = 0; i < 3; i++) w.recordRecoveryAttempt(4, Duration.ofSeconds(1));
        assertEquals(SagaStatus.IN_PROGRESS, w.getSagaStatus());
        assertNotNull(w.getNextRetryAt());
        w.recordRecoveryAttempt(4, Duration.ofSeconds(1));
        assertEquals(SagaStatus.MANUAL_INTERVENTION_REQUIRED, w.getSagaStatus());
        assertTrue(w.pendingActions().isEmpty());
    }

    @Test void synchronousWorkflowCannotBeDrivenAsSaga() {
        var w = OrderWorkflow.create(orderId, WorkflowMode.SYNCHRONOUS, "USD", "MOCK", false);
        assertThrows(RuntimeException.class, () -> w.startAsync(Map.of(productA, 1)));
    }
}
