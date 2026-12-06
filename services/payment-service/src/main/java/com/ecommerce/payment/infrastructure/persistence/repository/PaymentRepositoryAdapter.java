package com.ecommerce.payment.infrastructure.persistence.repository;
import com.ecommerce.payment.domain.model.Payment;
import com.ecommerce.payment.domain.repository.PaymentRepository;
import com.ecommerce.payment.infrastructure.persistence.mapper.PaymentPersistenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import java.util.*;
@Repository @RequiredArgsConstructor
public class PaymentRepositoryAdapter implements PaymentRepository {
    private final JpaPaymentRepository repository; private final PaymentPersistenceMapper mapper;
    @Override public Payment save(Payment value){return mapper.toDomain(repository.save(value == null ? null : mapper.toEntity(value)));}
    @Override public Optional<Payment> findById(UUID id){return repository.findById(id).map(mapper::toDomain);}
    @Override public Optional<Payment> findByOperationId(UUID id){return repository.findByOperationId(id).map(mapper::toDomain);}
    @Override public Optional<Payment> findByOperationIdForUpdate(UUID id){return repository.findByOperationIdForUpdate(id).map(mapper::toDomain);}
    @Override public Optional<Payment> findByIdForUpdate(UUID id){return repository.findByIdForUpdate(id).map(mapper::toDomain);}
    @Override public List<Payment> findByOrderId(UUID id){return repository.findByOrderIdOrderByCreatedAtDesc(id).stream().map(mapper::toDomain).toList();}
}
