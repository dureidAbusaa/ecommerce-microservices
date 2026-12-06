package com.ecommerce.messaging.outbox;

import com.ecommerce.logging.CorrelationContext;
import com.ecommerce.messaging.contract.MessageContext;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OutboxCorrelationTest {
    final EnvelopeFactory factory = new EnvelopeFactory(JsonMapper.builder().build());

    @Test void explicitCorrelationIdSurvivesIntoEveryDerivedMessage() {
        UUID order = UUID.randomUUID(), saga = UUID.randomUUID(), corr = UUID.randomUUID();
        var command = factory.create("ReserveInventory", order, saga, corr, UUID.randomUUID(), null, java.util.Map.of("q", 1));
        // a participant replies using the command's correlation id; the saga recovery re-send does the same
        var reply = factory.create("InventoryReserved", order, saga, command.correlationId(), command.operationId(), command.messageId(), java.util.Map.of());
        assertEquals(corr, command.correlationId());
        assertEquals(corr, reply.correlationId());
        assertEquals(command.messageId(), reply.causationId());
    }

    @Test void legacyCallersFallBackToSagaThenOrderId() {
        UUID order = UUID.randomUUID(), saga = UUID.randomUUID();
        assertEquals(saga, factory.create("X", order, saga, null, UUID.randomUUID(), null, java.util.Map.of()).correlationId());
        assertEquals(order, factory.create("X", order, null, null, UUID.randomUUID(), null, java.util.Map.of()).correlationId());
    }

    @Test void messageContextBindsIdsAndRestoresAfterwards() {
        var envelope = factory.create("X", UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, java.util.Map.of());
        MDC.put("correlationId", "previous-request-1");
        try (var ignored = MessageContext.open(envelope)) {
            assertEquals(envelope.correlationId().toString(), MDC.get(CorrelationContext.CORRELATION_ID));
            assertEquals(envelope.orderId().toString(), MDC.get(CorrelationContext.ORDER_ID));
            assertEquals(envelope.messageId().toString(), MDC.get(CorrelationContext.MESSAGE_ID));
        }
        assertEquals("previous-request-1", MDC.get(CorrelationContext.CORRELATION_ID));
        assertNull(MDC.get(CorrelationContext.ORDER_ID));
        MDC.clear();
    }
}
