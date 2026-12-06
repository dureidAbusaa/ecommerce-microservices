package com.ecommerce.payment.domain.repository;
import com.ecommerce.payment.domain.model.Payment;
import java.util.*;
public interface PaymentRepository {
    Payment save(Payment payment);
    Optional<Payment> findById(UUID id);
    Optional<Payment> findByOperationId(UUID operationId);
    Optional<Payment> findByOperationIdForUpdate(UUID operationId);
    Optional<Payment> findByIdForUpdate(UUID id);
    List<Payment> findByOrderId(UUID orderId);
}
