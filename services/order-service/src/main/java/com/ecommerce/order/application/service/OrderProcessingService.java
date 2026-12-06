package com.ecommerce.order.application.service;

import com.ecommerce.order.application.exception.*;
import com.ecommerce.order.application.model.*;
import com.ecommerce.order.application.port.*;
import com.ecommerce.order.domain.enums.WorkflowMode;
import com.ecommerce.order.domain.enums.WorkflowReservationStatus;
import com.ecommerce.order.domain.model.OrderWorkflow;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderProcessingService {
    private final OrderTransactionService transactions;
    private final InventoryGateway inventoryGateway;
    private final PaymentGateway paymentGateway;

    // Intentionally not transactional: every remote call is surrounded by short local checkpoints.
    public OrderDetails process(ProcessOrderCommand command, String idempotencyKey) {
        var created = transactions.createPending(command, idempotencyKey, WorkflowMode.SYNCHRONOUS);
        // A replayed request never re-runs the workflow: the original request owns it.
        if (created.replayed()) return created.details();
        try (var ignored = com.ecommerce.logging.CorrelationContext.open(java.util.Map.of(
                com.ecommerce.logging.CorrelationContext.ORDER_ID, created.details().order().getId()))) {
            return run(command, created.details());
        }
    }

    private OrderDetails run(ProcessOrderCommand command, OrderDetails details) {
        var order = details.order();
        var workflow = details.workflow();
        UUID orderId = order.getId();

        workflow.beginReservations();
        workflow = transactions.checkpoint(workflow);

        for (var entry : quantitiesByProduct(command).entrySet()) {
            UUID productId = entry.getKey();
            int quantity = entry.getValue();
            UUID operationId = UUID.randomUUID();
            workflow.requestReservation(operationId, productId, quantity);
            workflow = transactions.checkpoint(workflow); // intent is durable before the remote call
            try {
                log.info("Requesting inventory reservation orderId={} productId={} quantity={}", orderId, productId, quantity);
                var result = inventoryGateway.reserve(new ReserveInventoryCommand(operationId, productId, orderId, quantity));
                verifyReservation(result, orderId, quantity, ReservationState.RESERVED);
                workflow.reservationConfirmed(operationId, result.reservationId());
                workflow = transactions.checkpoint(workflow);
                log.info("Inventory reserved orderId={} productId={} reservationId={}", orderId, productId, result.reservationId());
            } catch (InventoryRejectedException rejected) {
                workflow.reservationRejected(operationId);
                compensateAndCancel(orderId, workflow, rejected.getMessage());
                throw new OrderProcessingRejectedException(orderId, "Order rejected because required inventory is unavailable");
            } catch (RuntimeException failure) {
                markUnknown(workflow, "Inventory reservation", failure);
                throw new IncompleteWorkflowException(orderId,
                        "Order remains pending because inventory reservation outcome is incomplete", failure);
            }
        }

        workflow.inventoryReserved();
        workflow = transactions.checkpoint(workflow);
        workflow.beginPayment();
        workflow = transactions.checkpoint(workflow);

        PaymentResult payment;
        try {
            log.info("Requesting payment orderId={} amount={} currency={}", orderId, order.getTotalAmount(), command.currency());
            payment = paymentGateway.process(new ProcessPaymentCommand(workflow.getPaymentOperationId(), orderId, order.getTotalAmount(), command.currency(),
                    command.paymentMethod(), command.simulatePaymentFailure()));
            verifyPayment(payment, orderId, order.getTotalAmount(), command.currency());
        } catch (RuntimeException failure) {
            markUnknown(workflow, "Payment processing", failure);
            throw new IncompleteWorkflowException(orderId,
                    "Order remains pending because payment outcome is unknown or invalid", failure);
        }

        if (payment.status() == PaymentState.FAILED) {
            workflow.paymentDeclined(payment.paymentId());
            workflow = transactions.checkpoint(workflow);
            log.warn("Payment declined orderId={} paymentId={}", orderId, payment.paymentId());
            compensateAndCancel(orderId, workflow, "Payment explicitly declined");
            throw new PaymentRejectedException(orderId, "Payment was declined; inventory reservations were released");
        }
        if (payment.status() != PaymentState.SUCCESS) {
            var failure = new InvalidRemoteResponseException("Payment response did not contain a terminal success or failure status");
            markUnknown(workflow, "Payment processing", failure);
            throw new IncompleteWorkflowException(orderId, "Order remains pending because payment outcome is invalid", failure);
        }

        workflow.paymentSucceeded(payment.paymentId());
        workflow = transactions.checkpoint(workflow);
        log.info("Payment succeeded orderId={} paymentId={}", orderId, payment.paymentId());
        workflow.beginCommit();
        workflow = transactions.checkpoint(workflow);

        for (var reservation : workflow.getReservations()) {
            if (reservation.status() != WorkflowReservationStatus.RESERVED) continue;
            try {
                log.info("Committing inventory orderId={} reservationId={}", orderId, reservation.reservationId());
                var committed = inventoryGateway.commit(reservation.reservationId());
                verifyReservation(committed, orderId, reservation.quantity(), ReservationState.COMMITTED);
                workflow.markCommitted(reservation.reservationId());
                workflow = transactions.checkpoint(workflow);
            } catch (RuntimeException failure) {
                workflow.commitIncomplete(safeDetails(failure));
                transactions.checkpoint(workflow);
                log.error("Inventory commit incomplete orderId={} reservationId={} paymentId={}",
                        orderId, reservation.reservationId(), payment.paymentId(), failure);
                throw new IncompleteWorkflowException(orderId,
                        "Payment succeeded but inventory commit is incomplete; reconciliation is required", failure);
            }
        }

        return transactions.confirm(orderId, workflow);
    }

    private void compensateAndCancel(UUID orderId, OrderWorkflow workflow, String reason) {
        workflow.beginCompensation(reason);
        workflow = transactions.checkpoint(workflow);
        for (var reservation : workflow.getReservations()) {
            if (reservation.status() != WorkflowReservationStatus.RESERVED) continue;
            try {
                log.info("Releasing inventory orderId={} reservationId={}", orderId, reservation.reservationId());
                var released = inventoryGateway.release(reservation.reservationId());
                verifyReservation(released, orderId, reservation.quantity(), ReservationState.RELEASED);
                workflow.markReleased(reservation.reservationId());
                workflow = transactions.checkpoint(workflow);
            } catch (RuntimeException failure) {
                workflow.compensationFailed(safeDetails(failure));
                transactions.checkpoint(workflow);
                log.error("Compensation failed orderId={} reservationId={}", orderId, reservation.reservationId(), failure);
                throw new CompensationFailedException(orderId,
                        "Order remains pending because inventory compensation failed", failure);
            }
        }
        transactions.cancel(orderId, workflow, reason);
    }

    private void markUnknown(OrderWorkflow workflow, String step, RuntimeException failure) {
        workflow.unknown(step, safeDetails(failure));
        transactions.checkpoint(workflow);
        log.error("Remote operation incomplete orderId={} step={}", workflow.getOrderId(), step, failure);
    }

    private Map<UUID, Integer> quantitiesByProduct(ProcessOrderCommand command) {
        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        command.items().forEach(item -> quantities.merge(item.productId(), item.quantity(), Math::addExact));
        return quantities;
    }

    private void verifyReservation(InventoryReservationResult result, UUID orderId, int quantity, ReservationState expected) {
        if (result == null || result.reservationId() == null || !orderId.equals(result.orderId())
                || result.quantity() != quantity || result.status() != expected)
            throw new InvalidRemoteResponseException("Inventory response does not match the requested operation");
    }

    private void verifyPayment(PaymentResult result, UUID orderId, java.math.BigDecimal amount, String currency) {
        if (result == null || result.paymentId() == null || !orderId.equals(result.orderId())
                || result.amount() == null || result.amount().compareTo(amount) != 0 || !currency.equals(result.currency()))
            throw new InvalidRemoteResponseException("Payment response does not match the order");
    }

    private String safeDetails(Throwable failure) {
        String value = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
        return value.length() <= 900 ? value : value.substring(0, 900);
    }
}
