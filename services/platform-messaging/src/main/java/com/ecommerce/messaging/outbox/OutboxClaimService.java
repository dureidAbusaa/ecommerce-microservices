package com.ecommerce.messaging.outbox;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OutboxClaimService {
    private final OutboxMessageRepository repository;
    @Value("${app.outbox.batch-size:20}") private int batchSize;
    private final String workerId = UUID.randomUUID().toString();

    @Transactional
    public List<OutboxMessageEntity> claimBatch() {
        Instant now = Instant.now();
        var messages = repository.findClaimable(now, batchSize);
        messages.forEach(message -> message.claim(workerId, now.plus(30, ChronoUnit.SECONDS)));
        return List.copyOf(messages);
    }

    @Transactional
    public void markPublished(UUID id) {
        repository.findById(id).orElseThrow().published();
    }

    @Transactional
    public void markFailed(UUID id, String error, int maxAttempts) {
        var message = repository.findById(id).orElseThrow();
        long delaySeconds = Math.min(300, 1L << Math.min(message.getAttemptCount(), 8));
        message.failed(error, Instant.now().plusSeconds(delaySeconds), maxAttempts);
    }
}
