package com.ecommerce.order.application.service;

import com.ecommerce.order.application.model.PaymentState;
import com.ecommerce.order.application.model.ReservationState;
import com.ecommerce.order.application.model.SagaEvent;
import com.ecommerce.order.application.port.InventoryGateway;
import com.ecommerce.order.application.port.PaymentGateway;
import com.ecommerce.order.domain.enums.WorkflowPaymentState;
import com.ecommerce.order.domain.model.OrderWorkflow;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Resolves unknown outcomes through synchronous Feign queries (never mutations). Runs OUTSIDE any database
 * transaction. A failed or timed-out query yields no observation: the outcome simply stays unknown.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SagaReconciler {
    private final InventoryGateway inventory;
    private final PaymentGateway payment;

    public List<SagaEvent> observe(OrderWorkflow workflow) {
        var events = new ArrayList<SagaEvent>();
        for (var r : workflow.getReservations()) {
            switch (r.status()) {
                case REQUESTED, RELEASE_REQUESTED, COMMIT_REQUESTED -> {
                    try {
                        inventory.findByOperation(r.operationId()).ifPresent(found -> {
                            if (r.status() == com.ecommerce.order.domain.enums.WorkflowReservationStatus.REQUESTED
                                    && found.status() == ReservationState.RESERVED)
                                events.add(new SagaEvent.InventoryReserved(r.operationId(), found.reservationId()));
                            if (r.status() == com.ecommerce.order.domain.enums.WorkflowReservationStatus.RELEASE_REQUESTED
                                    && found.status() == ReservationState.RELEASED)
                                events.add(new SagaEvent.InventoryReleased(r.operationId()));
                            if (r.status() == com.ecommerce.order.domain.enums.WorkflowReservationStatus.COMMIT_REQUESTED
                                    && found.status() == ReservationState.COMMITTED)
                                events.add(new SagaEvent.InventoryCommitted(r.operationId()));
                        });
                    } catch (RuntimeException unknown) {
                        log.warn("Inventory reconciliation query inconclusive orderId={} operationId={}: {}",
                                workflow.getOrderId(), r.operationId(), unknown.toString());
                    }
                }
                default -> { }
            }
        }
        try {
            if (workflow.getPaymentState() == WorkflowPaymentState.REQUESTED) {
                payment.findByOperation(workflow.getPaymentOperationId()).ifPresent(found -> {
                    if (found.status() == PaymentState.SUCCESS) events.add(new SagaEvent.PaymentSucceeded(found.paymentId()));
                    if (found.status() == PaymentState.FAILED) events.add(new SagaEvent.PaymentFailed(found.paymentId(), "Payment declined"));
                });
            } else if (workflow.getPaymentState() == WorkflowPaymentState.REFUND_REQUESTED) {
                payment.findByOperation(workflow.getPaymentOperationId()).ifPresent(found -> {
                    if (found.status() == PaymentState.REFUNDED) events.add(new SagaEvent.PaymentRefunded());
                });
            }
        } catch (RuntimeException unknown) {
            log.warn("Payment reconciliation query inconclusive orderId={} operationId={}: {}",
                    workflow.getOrderId(), workflow.getPaymentOperationId(), unknown.toString());
        }
        return events;
    }
}
