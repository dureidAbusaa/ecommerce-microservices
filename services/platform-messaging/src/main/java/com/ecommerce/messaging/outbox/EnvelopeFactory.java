package com.ecommerce.messaging.outbox;

import com.ecommerce.messaging.contract.MessageEnvelope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class EnvelopeFactory {
    private final ObjectMapper objectMapper;

    /** correlationId is the business-flow id persisted with the saga; it is copied unchanged onto every message. */
    public MessageEnvelope create(String type, UUID orderId, UUID sagaId, UUID correlationId, UUID operationId,
                                  UUID causationId, Object payload) {
        return new MessageEnvelope(UUID.randomUUID(), type, 1, Instant.now(), correlationId != null ? correlationId
                : sagaId != null ? sagaId : orderId,
                causationId, orderId, sagaId, operationId, objectMapper.valueToTree(payload));
    }

    public <T> T payload(MessageEnvelope envelope, Class<T> type) {
        return objectMapper.treeToValue(envelope.payload(), type);
    }
}
