package com.ecommerce.order.application.service;

import com.ecommerce.order.application.model.SagaEvent;
import com.ecommerce.order.application.port.SagaCommandPublisher;
import com.ecommerce.order.domain.enums.WorkflowMode;
import com.ecommerce.order.domain.model.*;
import com.ecommerce.order.domain.repository.OrderRepository;
import com.ecommerce.order.domain.repository.OrderWorkflowRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderSagaServiceTest {
    OrderRepository orders = mock(OrderRepository.class);
    OrderWorkflowRepository workflows = mock(OrderWorkflowRepository.class);
    SagaCommandPublisher publisher = mock(SagaCommandPublisher.class);
    OrderSagaService service = new OrderSagaService(orders, workflows, publisher);

    @Test void asynchronousEventsNeverTouchSynchronousWorkflows() {
        var sync = OrderWorkflow.create(UUID.randomUUID(), WorkflowMode.SYNCHRONOUS, "USD", "MOCK", false);
        when(workflows.findByOrderIdForUpdate(sync.getOrderId())).thenReturn(Optional.of(sync));

        service.handle(sync.getOrderId(), new SagaEvent.PaymentSucceeded(UUID.randomUUID()));
        service.recover(sync.getOrderId(), List.of());

        verify(workflows, never()).save(any());
        verifyNoInteractions(publisher);
    }

    @Test void unknownOrderEventIsIgnored() {
        when(workflows.findByOrderIdForUpdate(any())).thenReturn(Optional.empty());
        service.handle(UUID.randomUUID(), new SagaEvent.InventoryReleased(UUID.randomUUID()));
        verify(workflows, never()).save(any());
    }

    @Test void startPersistsStateAndEnqueuesCommandsTogether() {
        var wf = OrderWorkflow.create(UUID.randomUUID(), WorkflowMode.ASYNCHRONOUS, "USD", "MOCK", false);
        when(workflows.save(any())).thenAnswer(i -> i.getArgument(0));
        service.start(wf, Map.of(UUID.randomUUID(), 2), BigDecimal.TEN);
        verify(workflows).save(wf);
        verify(publisher).publish(eq(wf), eq(BigDecimal.TEN), argThat(list -> list.size() == 1));
    }
}
