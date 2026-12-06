package com.ecommerce.order.infrastructure.messaging;

import com.ecommerce.messaging.contract.MessageEnvelope;
import com.ecommerce.messaging.outbox.EnvelopeFactory;
import com.ecommerce.messaging.outbox.OutboxService;
import com.ecommerce.order.domain.enums.WorkflowMode;
import com.ecommerce.order.domain.model.OrderWorkflow;
import com.ecommerce.order.domain.model.SagaAction;
import com.ecommerce.order.infrastructure.config.FeignClientConfig;
import feign.RequestTemplate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SagaCorrelationTest {
    @Test void commandsCarryThePersistedWorkflowCorrelationIdEvenWithoutRequestContext() {
        UUID correlation = UUID.randomUUID();
        var workflow = OrderWorkflow.create(UUID.randomUUID(), WorkflowMode.ASYNCHRONOUS, "USD", "MOCK", false, correlation);
        var outbox = mock(OutboxService.class);
        var publisher = new SagaCommandOutbox(outbox, new EnvelopeFactory(JsonMapper.builder().build()));
        MDC.clear();                                           // e.g. a recovery/scheduler thread

        publisher.publish(workflow, BigDecimal.TEN, List.of(
                new SagaAction.ReserveInventory(UUID.randomUUID(), UUID.randomUUID(), 1),
                new SagaAction.ProcessPayment(UUID.randomUUID()),
                new SagaAction.ReleaseInventory(UUID.randomUUID(), UUID.randomUUID())));

        var captor = ArgumentCaptor.forClass(MessageEnvelope.class);
        verify(outbox, times(3)).enqueue(anyString(), anyString(), captor.capture());
        captor.getAllValues().forEach(e -> {
            assertEquals(correlation, e.correlationId());
            assertEquals(workflow.getSagaId(), e.sagaId());
            assertEquals(workflow.getOrderId(), e.orderId());
        });
    }

    @Test void workflowWithoutExplicitCorrelationFallsBackToSagaId() {
        var workflow = OrderWorkflow.create(UUID.randomUUID(), WorkflowMode.ASYNCHRONOUS, "USD", "MOCK", false);
        assertEquals(workflow.getSagaId(), workflow.getCorrelationId());
    }

    @Test void feignInterceptorForwardsCurrentCorrelationIdOnly() {
        var interceptor = new FeignClientConfig().correlationIdInterceptor();
        MDC.put("correlationId", "feign-corr-0001");
        var with = new RequestTemplate(); interceptor.apply(with);
        MDC.clear();
        var without = new RequestTemplate(); interceptor.apply(without);
        assertEquals(List.of("feign-corr-0001"), List.copyOf(with.headers().get("X-Correlation-ID")));
        assertFalse(without.headers().containsKey("X-Correlation-ID"));
    }
}
