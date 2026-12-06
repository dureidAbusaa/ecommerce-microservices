package com.ecommerce.messaging.contract;

import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record MessageEnvelope(
        UUID messageId,
        String messageType,
        int schemaVersion,
        Instant occurredAt,
        UUID correlationId,
        UUID causationId,
        UUID orderId,
        UUID sagaId,
        UUID operationId,
        JsonNode payload
) {
    public MessageEnvelope {
        if (messageId == null || messageType == null || messageType.isBlank() || schemaVersion < 1
                || occurredAt == null || correlationId == null || orderId == null || operationId == null || payload == null) {
            throw new IllegalArgumentException("Message envelope metadata is incomplete");
        }
    }
}
