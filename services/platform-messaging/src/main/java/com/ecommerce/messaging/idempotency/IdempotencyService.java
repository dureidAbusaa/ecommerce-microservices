package com.ecommerce.messaging.idempotency;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Durable idempotency ledger. Must be called inside the same local transaction as the business change it protects,
 * so a key is only ever visible together with its committed outcome.
 */
@Service
@RequiredArgsConstructor
public class IdempotencyService {
    /** Fingerprint of a record created by a cancel-before-arrival marker; any later request replays it. */
    public static final String TOMBSTONE = "0".repeat(64);
    private final IdempotencyRecordRepository repository;

    public sealed interface Claim permits Claim.Fresh, Claim.Replay { 
        record Fresh() implements Claim { }
        record Replay(UUID resourceId, String responsePayload) implements Claim { }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Claim claim(String scope, String key, String fingerprint) {
        if (repository.claim(scope, key, fingerprint, Instant.now()) == 1) return new Claim.Fresh();
        var existing = repository.findById(new IdempotencyRecordEntity.Key(scope, key)).orElseThrow();
        String stored = existing.getRequestFingerprint().trim();
        if (!stored.equals(fingerprint) && !stored.equals(TOMBSTONE)) throw new IdempotencyConflictException(scope, key);
        return new Claim.Replay(existing.getResourceId(), existing.getResponsePayload());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public java.util.Optional<IdempotencyRecordEntity> find(String scope, String key) {
        return repository.findById(new IdempotencyRecordEntity.Key(scope, key));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(String scope, String key, UUID resourceId, String responsePayload) {
        repository.findById(new IdempotencyRecordEntity.Key(scope, key)).orElseThrow().complete(resourceId, responsePayload);
    }

    public static String fingerprint(String canonicalRequest) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonicalRequest.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
