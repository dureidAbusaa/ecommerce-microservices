package com.ecommerce.payment.presentation.dto.response;
import com.ecommerce.payment.domain.enums.*;
import com.ecommerce.payment.domain.model.Payment;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
public record PaymentResponse(UUID id, UUID operationId, UUID orderId, BigDecimal amount, String currency, PaymentStatus status,
                              PaymentMethod paymentMethod, String transactionReference, Instant createdAt, Instant updatedAt) {
    public static PaymentResponse from(Payment p){return new PaymentResponse(p.getId(),p.getOperationId(),p.getOrderId(),p.getAmount(),p.getCurrency(),p.getStatus(),p.getPaymentMethod(),p.getTransactionReference(),p.getCreatedAt(),p.getUpdatedAt());}
}
