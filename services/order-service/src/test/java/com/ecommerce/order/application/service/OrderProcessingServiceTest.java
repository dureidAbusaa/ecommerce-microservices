package com.ecommerce.order.application.service;

import com.ecommerce.order.application.exception.*;
import com.ecommerce.order.application.model.*;
import com.ecommerce.order.application.port.*;
import com.ecommerce.order.domain.enums.*;
import com.ecommerce.order.domain.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderProcessingServiceTest {
    @Test void processesSuccessfulOrderAndConfirmsOnlyAfterCommits() {
        var f = new Fixture(oneItem());
        f.reserveSuccess(); f.payment(PaymentState.SUCCESS); f.commitSuccess();

        var result = f.service.process(f.command, null);

        assertEquals(OrderStatus.CONFIRMED, result.order().getStatus());
        assertEquals(OrderProcessingStatus.COMPLETED, result.workflow().getProcessingStatus());
        verify(f.inventory).commit(f.reservationId);
        verify(f.transactions).confirm(eq(f.order.getId()), any());
    }

    @Test void aggregatesRepeatedProductsAndProcessesMultipleProducts() {
        UUID first = UUID.randomUUID(); UUID second = UUID.randomUUID();
        var command = command(List.of(item(first, 1, "2.00"), item(first, 2, "2.00"), item(second, 1, "3.00")));
        var f = new Fixture(command); f.reserveSuccess(); f.payment(PaymentState.SUCCESS); f.commitSuccess();

        f.service.process(command, null);

        verify(f.inventory).reserve(argThat(value -> value.productId().equals(first) && value.quantity() == 3));
        verify(f.inventory).reserve(argThat(value -> value.productId().equals(second) && value.quantity() == 1));
        verify(f.inventory, times(2)).commit(any());
        verify(f.payment).process(argThat(value -> value.amount().compareTo(new BigDecimal("9.00")) == 0));
    }

    @Test void insufficientInventoryDoesNotInitiatePayment() {
        var f = new Fixture(oneItem());
        when(f.inventory.reserve(any())).thenThrow(new InventoryRejectedException("insufficient"));

        var error = assertThrows(OrderProcessingRejectedException.class, () -> f.service.process(f.command, null));

        assertEquals(f.order.getId(), error.getOrderId());
        assertEquals(OrderStatus.CANCELLED, f.order.getStatus());
        verifyNoInteractions(f.payment);
    }

    @Test void partialReservationFailureReleasesEarlierReservationExactlyOnce() {
        var f = new Fixture(twoItems());
        f.reserveThenReject(); f.releaseSuccess();

        assertThrows(OrderProcessingRejectedException.class, () -> f.service.process(f.command, null));

        verify(f.inventory, times(1)).release(f.reservationId);
        verifyNoInteractions(f.payment);
        assertEquals(OrderStatus.CANCELLED, f.order.getStatus());
    }

    @Test void explicitPaymentRejectionReleasesInventoryAndPreservesPaymentReference() {
        var f = new Fixture(oneItem()); f.reserveSuccess(); f.payment(PaymentState.FAILED); f.releaseSuccess();

        assertThrows(PaymentRejectedException.class, () -> f.service.process(f.command, null));

        verify(f.inventory).release(f.reservationId);
        assertEquals(f.paymentId, f.workflow.getPaymentId());
        assertEquals(OrderStatus.CANCELLED, f.order.getStatus());
    }

    @Test void inventoryUnavailableLeavesOrderPendingAndSkipsPayment() {
        var f = new Fixture(oneItem());
        when(f.inventory.reserve(any())).thenThrow(new RemoteServiceUnavailableException("inventory-service", "reserve", new RuntimeException()));

        assertThrows(IncompleteWorkflowException.class, () -> f.service.process(f.command, null));

        assertEquals(OrderStatus.PENDING, f.order.getStatus());
        assertEquals(OrderProcessingStatus.INCOMPLETE_UNKNOWN, f.workflow.getProcessingStatus());
        verifyNoInteractions(f.payment);
    }

    @Test void paymentUnavailablePreservesReservationsWithoutUnsafeRelease() {
        var f = new Fixture(oneItem()); f.reserveSuccess();
        when(f.payment.process(any())).thenThrow(new RemoteServiceUnavailableException("payment-service", "process", new RuntimeException()));

        assertThrows(IncompleteWorkflowException.class, () -> f.service.process(f.command, null));

        verify(f.inventory, never()).release(any());
        assertEquals(OrderStatus.PENDING, f.order.getStatus());
        assertEquals(WorkflowReservationStatus.RESERVED, f.workflow.getReservations().getFirst().status());
    }

    @Test void paymentTimeoutIsUnknownAndDoesNotReleaseInventory() {
        var f = new Fixture(oneItem()); f.reserveSuccess();
        when(f.payment.process(any())).thenThrow(new RemoteOperationTimeoutException("payment-service", "process", new RuntimeException()));

        assertThrows(IncompleteWorkflowException.class, () -> f.service.process(f.command, null));

        verify(f.inventory, never()).release(any());
        assertEquals(OrderProcessingStatus.INCOMPLETE_UNKNOWN, f.workflow.getProcessingStatus());
    }

    @Test void commitFailureAfterPaymentDoesNotConfirmOrBlindlyRefund() {
        var f = new Fixture(oneItem()); f.reserveSuccess(); f.payment(PaymentState.SUCCESS);
        when(f.inventory.commit(any())).thenThrow(new RemoteServerException("inventory-service", "commit", 500, new RuntimeException()));

        assertThrows(IncompleteWorkflowException.class, () -> f.service.process(f.command, null));

        assertEquals(OrderStatus.PENDING, f.order.getStatus());
        assertEquals(OrderProcessingStatus.COMMIT_INCOMPLETE, f.workflow.getProcessingStatus());
        verify(f.payment, never()).refund(any());
        verify(f.transactions, never()).confirm(any(), any());
    }

    @Test void compensationFailureDoesNotCancelOrder() {
        var f = new Fixture(twoItems()); f.reserveThenReject();
        when(f.inventory.release(any())).thenThrow(new RemoteServiceUnavailableException("inventory-service", "release", new RuntimeException()));

        assertThrows(CompensationFailedException.class, () -> f.service.process(f.command, null));

        assertEquals(OrderStatus.PENDING, f.order.getStatus());
        assertEquals(OrderProcessingStatus.COMPENSATION_FAILED, f.workflow.getProcessingStatus());
        verify(f.transactions, never()).cancel(any(), any(), anyString());
    }

    @Test void invalidRemoteResponseIsNotTreatedAsBusinessRejection() {
        var f = new Fixture(oneItem());
        when(f.inventory.reserve(any())).thenReturn(new InventoryReservationResult(UUID.randomUUID(), UUID.randomUUID(),
                f.order.getId(), 99, ReservationState.RESERVED));

        assertThrows(IncompleteWorkflowException.class, () -> f.service.process(f.command, null));

        assertEquals(OrderStatus.PENDING, f.order.getStatus());
        assertEquals(OrderProcessingStatus.INCOMPLETE_UNKNOWN, f.workflow.getProcessingStatus());
    }

    @Test void persistsReferencesAndCheckpoints() {
        var f = new Fixture(oneItem()); f.reserveSuccess(); f.payment(PaymentState.SUCCESS); f.commitSuccess();

        var result = f.service.process(f.command, null);

        assertEquals(f.paymentId, result.workflow().getPaymentId());
        assertEquals(f.reservationId, result.workflow().getReservations().getFirst().reservationId());
        assertEquals(WorkflowReservationStatus.COMMITTED, result.workflow().getReservations().getFirst().status());
        verify(f.transactions, atLeast(6)).checkpoint(any());
    }

    @Test void orchestrationMethodIsNotTransactional() throws Exception {
        assertNull(OrderProcessingService.class.getMethod("process", ProcessOrderCommand.class, String.class).getAnnotation(Transactional.class));
        assertNotNull(OrderTransactionService.class.getMethod("checkpoint", OrderWorkflow.class).getAnnotation(Transactional.class));
    }

    private static ProcessOrderCommand oneItem() { return command(List.of(item(UUID.randomUUID(), 2, "5.00"))); }
    private static ProcessOrderCommand twoItems() { return command(List.of(item(UUID.randomUUID(), 1, "5.00"), item(UUID.randomUUID(), 1, "5.00"))); }
    private static ProcessOrderCommand command(List<OrderItemCommand> items) { return new ProcessOrderCommand(UUID.randomUUID(), items, "USD", PaymentMethod.MOCK, false); }
    private static OrderItemCommand item(UUID id, int quantity, String price) { return new OrderItemCommand(id, quantity, new BigDecimal(price)); }

    private static class Fixture {
        final OrderTransactionService transactions = mock(OrderTransactionService.class);
        final InventoryGateway inventory = mock(InventoryGateway.class);
        final PaymentGateway payment = mock(PaymentGateway.class);
        final OrderProcessingService service = new OrderProcessingService(transactions, inventory, payment);
        final ProcessOrderCommand command;
        final Order order;
        final OrderWorkflow workflow;
        final UUID reservationId = UUID.randomUUID();
        final UUID paymentId = UUID.randomUUID();
        int reservationSequence;

        Fixture(ProcessOrderCommand command) {
            this.command = command;
            order = Order.create(command.customerId(), command.items().stream()
                    .map(value -> OrderItem.create(value.productId(), value.quantity(), value.unitPrice())).toList());
            workflow = OrderWorkflow.create(order.getId(), WorkflowMode.SYNCHRONOUS, "USD", "MOCK", false);
            when(transactions.createPending(command, null, WorkflowMode.SYNCHRONOUS))
                    .thenReturn(new OrderTransactionService.CreatedOrder(new OrderDetails(order, workflow), false));
            when(transactions.checkpoint(any())).thenAnswer(invocation -> invocation.getArgument(0));
            when(transactions.confirm(eq(order.getId()), any())).thenAnswer(invocation -> {
                OrderWorkflow value = invocation.getArgument(1); order.confirm(); value.completed(); return new OrderDetails(order, value);
            });
            when(transactions.cancel(eq(order.getId()), any(), anyString())).thenAnswer(invocation -> {
                OrderWorkflow value = invocation.getArgument(1); order.cancel(); value.cancelled(invocation.getArgument(2)); return new OrderDetails(order, value);
            });
        }

        void reserveSuccess() {
            when(inventory.reserve(any())).thenAnswer(invocation -> {
                ReserveInventoryCommand value = invocation.getArgument(0);
                UUID id = reservationSequence++ == 0 ? reservationId : UUID.randomUUID();
                return new InventoryReservationResult(id, UUID.randomUUID(), value.orderId(), value.quantity(), ReservationState.RESERVED);
            });
        }
        void reserveThenReject() {
            when(inventory.reserve(any())).thenAnswer(invocation -> {
                ReserveInventoryCommand value = invocation.getArgument(0);
                if (reservationSequence++ == 0) return new InventoryReservationResult(reservationId, UUID.randomUUID(), value.orderId(), value.quantity(), ReservationState.RESERVED);
                throw new InventoryRejectedException("insufficient");
            });
        }
        void payment(PaymentState state) {
            when(payment.process(any())).thenAnswer(invocation -> {
                ProcessPaymentCommand value = invocation.getArgument(0);
                return new PaymentResult(paymentId, value.orderId(), value.amount(), value.currency(), state, "mock-ref");
            });
        }
        void releaseSuccess() {
            when(inventory.release(any())).thenAnswer(invocation -> new InventoryReservationResult(invocation.getArgument(0),
                    UUID.randomUUID(), order.getId(), workflow.getReservations().getFirst().quantity(), ReservationState.RELEASED));
        }
        void commitSuccess() {
            when(inventory.commit(any())).thenAnswer(invocation -> {
                UUID id = invocation.getArgument(0);
                var reference = workflow.getReservations().stream().filter(value -> value.reservationId().equals(id)).findFirst().orElseThrow();
                return new InventoryReservationResult(id, UUID.randomUUID(), order.getId(), reference.quantity(), ReservationState.COMMITTED);
            });
        }
    }
}
