package com.ecommerce.messaging.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecordEntity, IdempotencyRecordEntity.Key> {
    /** Atomic claim of a key; waits for a concurrent in-flight transaction on the same key, then reports 0 if it won. */
    @Modifying
    @Query(value = """
            INSERT INTO idempotency_records (scope, idempotency_key, request_fingerprint, status, created_at)
            VALUES (:scope, :key, :fingerprint, 'IN_PROGRESS', :now)
            ON CONFLICT (scope, idempotency_key) DO NOTHING
            """, nativeQuery = true)
    int claim(@Param("scope") String scope, @Param("key") String key,
              @Param("fingerprint") String fingerprint, @Param("now") Instant now);
}
