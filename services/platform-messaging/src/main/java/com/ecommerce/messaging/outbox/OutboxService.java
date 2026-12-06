package com.ecommerce.messaging.outbox;

import com.ecommerce.messaging.contract.MessageEnvelope;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OutboxService {
    private final OutboxMessageRepository repository;
    private final ObjectMapper objectMapper;

    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void enqueue(String exchange, String routingKey, MessageEnvelope envelope) {
        try {
            repository.save(new OutboxMessageEntity(envelope.messageId(), envelope.orderId(), exchange, routingKey,
                    envelope.messageType(), objectMapper.writeValueAsString(envelope), envelope.occurredAt()));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Unable to serialize outbox message " + envelope.messageId(), exception);
        }
    }
}
