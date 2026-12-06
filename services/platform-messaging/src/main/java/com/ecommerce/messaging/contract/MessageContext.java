package com.ecommerce.messaging.contract;

import com.ecommerce.logging.CorrelationContext;

import java.util.LinkedHashMap;

/** Binds the correlation/business identifiers of a message to the MDC for the duration of its processing. */
public final class MessageContext {
    private MessageContext() { }

    public static CorrelationContext.Scope open(MessageEnvelope envelope) {
        var values = new LinkedHashMap<String, Object>();
        values.put(CorrelationContext.CORRELATION_ID, envelope.correlationId());
        values.put(CorrelationContext.ORDER_ID, envelope.orderId());
        values.put(CorrelationContext.SAGA_ID, envelope.sagaId());
        values.put(CorrelationContext.OPERATION_ID, envelope.operationId());
        values.put(CorrelationContext.MESSAGE_ID, envelope.messageId());
        return CorrelationContext.open(values);
    }
}
