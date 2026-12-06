package com.ecommerce.messaging.idempotency;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "idempotency_records")
@IdClass(IdempotencyRecordEntity.Key.class)
public class IdempotencyRecordEntity {
    public record Key(String scope, String idempotencyKey) implements Serializable { }

    @Id @Column(length = 80) private String scope;
    @Id @Column(name = "idempotency_key", length = 160) private String idempotencyKey;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "request_fingerprint", nullable = false, length = 64) private String requestFingerprint;
    @Column(nullable = false, length = 20) private String status;
    @Column(name = "resource_id") private UUID resourceId;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "response_payload", columnDefinition = "jsonb") private String responsePayload;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "completed_at") private Instant completedAt;

    protected IdempotencyRecordEntity() { }

    public void complete(UUID resourceId, String responsePayload) {
        this.status = "COMPLETED"; this.resourceId = resourceId; this.responsePayload = responsePayload; this.completedAt = Instant.now();
    }
    public String getScope() { return scope; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public String getStatus() { return status; }
    public UUID getResourceId() { return resourceId; }
    public String getResponsePayload() { return responsePayload; }
}
