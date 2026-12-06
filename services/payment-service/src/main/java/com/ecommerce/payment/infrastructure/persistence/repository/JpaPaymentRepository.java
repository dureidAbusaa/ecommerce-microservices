package com.ecommerce.payment.infrastructure.persistence.repository;
import com.ecommerce.payment.infrastructure.persistence.entity.PaymentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface JpaPaymentRepository extends JpaRepository<PaymentEntity, UUID> {
    List<PaymentEntity> findByOrderIdOrderByCreatedAtDesc(UUID orderId);
    Optional<PaymentEntity> findByOperationId(UUID operationId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from PaymentEntity p where p.operationId = :operationId")
    Optional<PaymentEntity> findByOperationIdForUpdate(@org.springframework.data.repository.query.Param("operationId") UUID operationId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from PaymentEntity p where p.id = :id")
    Optional<PaymentEntity> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") UUID id);
}
