package com.ecommerce.order.infrastructure.persistence.repository;

import com.ecommerce.order.domain.enums.SagaStatus;
import com.ecommerce.order.domain.enums.WorkflowMode;
import com.ecommerce.order.infrastructure.persistence.entity.OrderWorkflowEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JpaOrderWorkflowRepository extends JpaRepository<OrderWorkflowEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from OrderWorkflowEntity w where w.orderId = :orderId")
    Optional<OrderWorkflowEntity> findForUpdate(@Param("orderId") UUID orderId);

    @Query("""
            select w.orderId from OrderWorkflowEntity w
            where w.workflowMode = :mode and w.sagaStatus in :statuses and w.updatedAt < :staleBefore
              and (w.nextRetryAt is null or w.nextRetryAt <= :now)
            order by w.updatedAt
            """)
    List<UUID> findRecoverable(@Param("mode") WorkflowMode mode, @Param("statuses") Collection<SagaStatus> statuses,
                               @Param("staleBefore") Instant staleBefore, @Param("now") Instant now, Pageable pageable);
}
