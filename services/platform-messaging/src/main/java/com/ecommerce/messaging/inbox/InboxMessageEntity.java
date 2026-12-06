package com.ecommerce.messaging.inbox;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inbox_messages")
public class InboxMessageEntity {
    @Id @Column(name = "message_id") private UUID messageId;
    @Column(nullable = false, length = 120) private String handler;
    @Column(name = "operation_id") private UUID operationId;
    @Column(nullable = false, length = 20) private String status;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable = false, columnDefinition = "jsonb") private String payload;
    @Column(name = "received_at", nullable = false) private Instant receivedAt;
    @Column(name = "processed_at") private Instant processedAt;
    @Column(name = "last_error", length = 1000) private String lastError;

    protected InboxMessageEntity() { }

    public InboxMessageEntity(UUID messageId, String handler, UUID operationId, String payload) {
        this.messageId = messageId; this.handler = handler; this.operationId = operationId;
        this.payload = payload; this.status = "PROCESSED"; this.receivedAt = Instant.now(); this.processedAt = Instant.now();
    }
}
