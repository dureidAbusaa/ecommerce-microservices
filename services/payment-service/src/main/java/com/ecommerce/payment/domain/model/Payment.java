package com.ecommerce.payment.domain.model;

import com.ecommerce.payment.domain.enums.*;
import com.ecommerce.payment.domain.exception.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

public class Payment {
    private final UUID id;
    private final UUID operationId;
    private final UUID orderId;
    private final BigDecimal amount;
    private final String currency;
    private PaymentStatus status;
    private final PaymentMethod paymentMethod;
    private String transactionReference;
    private final Instant createdAt;
    private Instant updatedAt;

    private Payment(UUID id, UUID operationId, UUID orderId, BigDecimal amount, String currency, PaymentStatus status,
                    PaymentMethod paymentMethod, String transactionReference, Instant createdAt, Instant updatedAt) {
        if (id == null || operationId == null || orderId == null) throw new DomainValidationException("Payment, operation, and order IDs are required");
        if (amount == null || amount.signum() <= 0) throw new DomainValidationException("Payment amount must be greater than zero");
        validateCurrency(currency);
        if (status == null || paymentMethod == null || createdAt == null || updatedAt == null)
            throw new DomainValidationException("Payment state, method, and timestamps are required");
        this.id = id; this.operationId = operationId; this.orderId = orderId; this.amount = amount; this.currency = currency;
        this.status = status; this.paymentMethod = paymentMethod; this.transactionReference = transactionReference;
        this.createdAt = createdAt; this.updatedAt = updatedAt;
    }

    public static Payment create(UUID orderId, BigDecimal amount, String currency, PaymentMethod method) {
        return create(UUID.randomUUID(), orderId, amount, currency, method);
    }

    public static Payment create(UUID operationId, UUID orderId, BigDecimal amount, String currency, PaymentMethod method) {
        var now = Instant.now();
        return new Payment(UUID.randomUUID(), operationId, orderId, amount, currency, PaymentStatus.PENDING, method, null, now, now);
    }

    public static Payment reconstitute(UUID id, UUID operationId, UUID orderId, BigDecimal amount, String currency, PaymentStatus status,
                                        PaymentMethod method, String transactionReference, Instant createdAt, Instant updatedAt) {
        return new Payment(id, operationId, orderId, amount, currency, status, method, transactionReference, createdAt, updatedAt);
    }

    public void markSuccessful(String reference) {
        ensurePending();
        if (reference == null || reference.isBlank()) throw new DomainValidationException("Transaction reference is required for success");
        transactionReference = reference;
        status = PaymentStatus.SUCCESS;
        updatedAt = Instant.now();
    }

    public void markFailed(String reference) {
        ensurePending();
        transactionReference = reference;
        status = PaymentStatus.FAILED;
        updatedAt = Instant.now();
    }

    public void refund() {
        if (status != PaymentStatus.SUCCESS) throw new InvalidPaymentStateException("Only successful payments can be refunded");
        status = PaymentStatus.REFUNDED;
        updatedAt = Instant.now();
    }

    private void ensurePending() {
        if (status != PaymentStatus.PENDING) throw new InvalidPaymentStateException("Only pending payments can be processed");
    }

    private static void validateCurrency(String value) {
        if (value == null || !value.matches("[A-Z]{3}")) throw new DomainValidationException("Currency must be a three-letter uppercase ISO 4217 code");
        try {
            if (Currency.getInstance(value).getDefaultFractionDigits() < 0) {
                throw new DomainValidationException("Currency must represent a supported monetary tender: " + value);
            }
        } catch (IllegalArgumentException ex) {
            throw new DomainValidationException("Unsupported currency code: " + value);
        }
    }

    public UUID getId() { return id; } public UUID getOperationId() { return operationId; } public UUID getOrderId() { return orderId; }
    public BigDecimal getAmount() { return amount; } public String getCurrency() { return currency; }
    public PaymentStatus getStatus() { return status; } public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public String getTransactionReference() { return transactionReference; }
    public Instant getCreatedAt() { return createdAt; } public Instant getUpdatedAt() { return updatedAt; }
}
