package com.ecommerce.messaging.outbox;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_messages")
public class OutboxMessageEntity {
    @Id private UUID id;
    @Column(name = "aggregate_id", nullable = false) private UUID aggregateId;
    @Column(name = "exchange_name", nullable = false, length = 120) private String exchangeName;
    @Column(name = "routing_key", nullable = false, length = 120) private String routingKey;
    @Column(name = "message_type", nullable = false, length = 120) private String messageType;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable = false, columnDefinition = "jsonb") private String payload;
    @Column(nullable = false, length = 20) private String status;
    @Column(name = "attempt_count", nullable = false) private int attemptCount;
    @Column(name = "next_attempt_at", nullable = false) private Instant nextAttemptAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "published_at") private Instant publishedAt;
    @Column(name = "locked_by", length = 120) private String lockedBy;
    @Column(name = "locked_until") private Instant lockedUntil;
    @Column(name = "last_error", length = 1000) private String lastError;
    @Version private long version;

    protected OutboxMessageEntity() { }

    public OutboxMessageEntity(UUID id, UUID aggregateId, String exchangeName, String routingKey,
                               String messageType, String payload, Instant now) {
        this.id = id; this.aggregateId = aggregateId; this.exchangeName = exchangeName;
        this.routingKey = routingKey; this.messageType = messageType; this.payload = payload;
        this.status = "PENDING"; this.nextAttemptAt = now; this.createdAt = now;
    }

    public void claim(String worker, Instant until) {
        status = "PROCESSING"; lockedBy = worker; lockedUntil = until; attemptCount++;
    }
    public void published() {
        status = "PUBLISHED"; publishedAt = Instant.now(); lockedBy = null; lockedUntil = null; lastError = null;
    }
    public void failed(String error, Instant retryAt, int maxAttempts) {
        status = attemptCount >= maxAttempts ? "FAILED" : "PENDING";
        String detail = error == null ? "Unknown publication error" : error;
        lastError = detail.substring(0, Math.min(1000, detail.length()));
        nextAttemptAt = retryAt; lockedBy = null; lockedUntil = null;
    }
    public UUID getId() { return id; }
    public UUID getAggregateId() { return aggregateId; }
    public String getExchangeName() { return exchangeName; }
    public String getRoutingKey() { return routingKey; }
    public String getMessageType() { return messageType; }
    public String getPayload() { return payload; }
    public int getAttemptCount() { return attemptCount; }
}
