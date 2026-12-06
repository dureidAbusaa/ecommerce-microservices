package com.ecommerce.messaging.inbox;

import com.ecommerce.messaging.contract.MessageEnvelope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs a message handler exactly-once-effectively: the inbox row, the business change and any outbox rows
 * commit in one local transaction. A redelivered messageId is acknowledged without re-running the handler.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InboxProcessor {
    private final InboxMessageRepository repository;
    private final TransactionTemplate transactions;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    /** @return true if the handler ran, false if the message was a duplicate. */
    public boolean process(String handler, MessageEnvelope envelope, Runnable action) {
        try {
            return Boolean.TRUE.equals(transactions.execute(status -> {
                if (repository.existsById(envelope.messageId())) return false;
                repository.saveAndFlush(new InboxMessageEntity(envelope.messageId(), handler, envelope.operationId(),
                        objectMapper.writeValueAsString(envelope)));
                action.run();
                return true;
            }));
        } catch (DataIntegrityViolationException duplicate) {
            if (repository.existsById(envelope.messageId())) {
                log.info("Duplicate message ignored handler={} messageId={}", handler, envelope.messageId());
                return false;
            }
            throw duplicate;
        }
    }
}
