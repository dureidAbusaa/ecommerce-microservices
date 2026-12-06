package com.ecommerce.order.infrastructure.persistence.repository;

import com.ecommerce.order.domain.model.OrderWorkflow;
import com.ecommerce.order.domain.repository.OrderWorkflowRepository;
import com.ecommerce.order.infrastructure.persistence.mapper.OrderWorkflowPersistenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class OrderWorkflowRepositoryAdapter implements OrderWorkflowRepository {
    private final JpaOrderWorkflowRepository repository;
    private final OrderWorkflowPersistenceMapper mapper;

    @Override public OrderWorkflow save(OrderWorkflow workflow) { return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(workflow))); }
    @Override public Optional<OrderWorkflow> findByOrderId(UUID orderId) { return repository.findById(orderId).map(mapper::toDomain); }
    @Override public java.util.List<OrderWorkflow> findAll() { return repository.findAll().stream().map(mapper::toDomain).toList(); }

    @Override public Optional<OrderWorkflow> findByOrderIdForUpdate(UUID orderId) { return repository.findForUpdate(orderId).map(mapper::toDomain); }
    @Override public java.util.List<UUID> findRecoverableAsyncOrderIds(java.time.Instant staleBefore, java.time.Instant now, int limit) {
        return repository.findRecoverable(com.ecommerce.order.domain.enums.WorkflowMode.ASYNCHRONOUS,
                java.util.List.of(com.ecommerce.order.domain.enums.SagaStatus.IN_PROGRESS,
                        com.ecommerce.order.domain.enums.SagaStatus.COMPENSATING,
                        com.ecommerce.order.domain.enums.SagaStatus.RECOVERY_REQUIRED),
                staleBefore, now, org.springframework.data.domain.PageRequest.of(0, limit));
    }
}
