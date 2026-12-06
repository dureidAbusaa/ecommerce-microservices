package com.ecommerce.order.domain.repository;

import com.ecommerce.order.domain.model.OrderWorkflow;

import java.time.Instant;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface OrderWorkflowRepository {
    OrderWorkflow save(OrderWorkflow workflow);
    Optional<OrderWorkflow> findByOrderId(UUID orderId);
    List<OrderWorkflow> findAll();
    /** Row-locks the workflow for the rest of the current transaction (serializes saga events per order). */
    Optional<OrderWorkflow> findByOrderIdForUpdate(UUID orderId);
    List<UUID> findRecoverableAsyncOrderIds(Instant staleBefore, Instant now, int limit);
}
