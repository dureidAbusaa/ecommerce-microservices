package com.ecommerce.order.application.service;

import com.ecommerce.logging.CorrelationContext;
import com.ecommerce.order.domain.model.OrderWorkflow;
import com.ecommerce.order.domain.repository.OrderWorkflowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Restart-safe recovery: all state is in PostgreSQL, so a scan after a crash resumes every unfinished saga. */
@Service
@RequiredArgsConstructor
@Slf4j
public class SagaRecoveryService {
    private final OrderWorkflowRepository workflows;
    private final SagaReconciler reconciler;
    private final OrderSagaService saga;
    @Value("${app.saga.stale-after-seconds:30}") private long staleAfterSeconds;
    @Value("${app.saga.recovery-batch-size:20}") private int batchSize;

    @Scheduled(fixedDelayString = "${app.saga.recovery-delay-ms:10000}", initialDelayString = "${app.saga.recovery-initial-delay-ms:15000}")
    public void recoverStale() {
        var now = Instant.now();
        var ids = workflows.findRecoverableAsyncOrderIds(now.minus(Duration.ofSeconds(staleAfterSeconds)), now, batchSize);
        for (UUID id : ids) {
            try { recover(id); }
            catch (RuntimeException failure) { log.error("Saga recovery failed orderId={}", id, failure); }
        }
    }

    /** Also exposed through POST /api/orders/{id}/reconcile. Queries run with no transaction and no lock held. */
    public void recover(UUID orderId) {
        OrderWorkflow snapshot = workflows.findByOrderId(orderId).orElse(null);
        if (snapshot == null) return;
        // Scheduler threads have no request context: restore the saga's persisted correlation identity.
        var context = new java.util.LinkedHashMap<String, Object>();
        context.put(CorrelationContext.CORRELATION_ID, snapshot.getCorrelationId());
        context.put(CorrelationContext.ORDER_ID, orderId);
        context.put(CorrelationContext.SAGA_ID, snapshot.getSagaId());
        try (var ignored = CorrelationContext.open(context)) {
            saga.recover(orderId, reconciler.observe(snapshot));
        }
    }
}
