package com.ecommerce.payment.infrastructure.persistence.entity;

import com.ecommerce.payment.domain.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "payments")
public class PaymentEntity {
    @Id private UUID id;
    @Column(name = "operation_id", nullable = false, unique = true) private UUID operationId;
    @Column(name = "order_id", nullable = false) private UUID orderId;
    @Column(nullable = false, precision = 19, scale = 2) private BigDecimal amount;
    @Column(nullable = false, length = 3) private String currency;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private PaymentStatus status;
    @Enumerated(EnumType.STRING) @Column(name = "payment_method", nullable = false, length = 20) private PaymentMethod paymentMethod;
    @Column(name = "transaction_reference", length = 100) private String transactionReference;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected PaymentEntity() { }
    public PaymentEntity(UUID id, UUID operationId, UUID orderId, BigDecimal amount, String currency, PaymentStatus status,
                         PaymentMethod method, String reference, Instant createdAt, Instant updatedAt) {
        this.id=id; this.operationId=operationId; this.orderId=orderId; this.amount=amount; this.currency=currency; this.status=status;
        this.paymentMethod=method; this.transactionReference=reference; this.createdAt=createdAt; this.updatedAt=updatedAt;
    }
    public UUID getId(){return id;} public UUID getOperationId(){return operationId;} public UUID getOrderId(){return orderId;} public BigDecimal getAmount(){return amount;}
    public String getCurrency(){return currency;} public PaymentStatus getStatus(){return status;}
    public PaymentMethod getPaymentMethod(){return paymentMethod;} public String getTransactionReference(){return transactionReference;}
    public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
