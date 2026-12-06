package com.ecommerce.messaging.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OutboxMessageRepository extends JpaRepository<OutboxMessageEntity, UUID> {
    @Query(value = """
            SELECT * FROM outbox_messages
            WHERE next_attempt_at <= :now
              AND (status = 'PENDING' OR (status = 'PROCESSING' AND locked_until < :now))
            ORDER BY created_at
            FOR UPDATE SKIP LOCKED
            LIMIT :batchSize
            """, nativeQuery = true)
    List<OutboxMessageEntity> findClaimable(@Param("now") Instant now, @Param("batchSize") int batchSize);
}
