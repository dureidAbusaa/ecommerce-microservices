package com.ecommerce.payment.infrastructure.persistence.mapper;
import com.ecommerce.payment.domain.model.Payment;
import com.ecommerce.payment.infrastructure.persistence.entity.PaymentEntity;
import org.springframework.stereotype.Component;
@Component
public class PaymentPersistenceMapper {
    public PaymentEntity toEntity(Payment p) { return new PaymentEntity(p.getId(),p.getOperationId(),p.getOrderId(),p.getAmount(),p.getCurrency(),p.getStatus(),p.getPaymentMethod(),p.getTransactionReference(),p.getCreatedAt(),p.getUpdatedAt()); }
    public Payment toDomain(PaymentEntity e) { return Payment.reconstitute(e.getId(),e.getOperationId(),e.getOrderId(),e.getAmount(),e.getCurrency(),e.getStatus(),e.getPaymentMethod(),e.getTransactionReference(),e.getCreatedAt(),e.getUpdatedAt()); }
}
