package com.ecommerce.order.application.service;

import com.ecommerce.order.application.model.SagaEvent;
import com.ecommerce.order.application.port.SagaCommandPublisher;
import com.ecommerce.order.domain.enums.WorkflowMode;
import com.ecommerce.order.domain.model.OrderWorkflow;
import com.ecommerce.order.domain.model.SagaAction;
import com.ecommerce.order.domain.repository.OrderRepository;
import com.ecommerce.order.domain.repository.OrderWorkflowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;

/**
 * Orchestrates the asynchronous saga. Every public method is ONE short local transaction: lock the workflow row,
 * apply transitions, persist state, update the order aggregate and enqueue commands in the outbox. No remote
 * call ever happens while the lock is held.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderSagaService {
    private final OrderRepository orderRepository;
    private final OrderWorkflowRepository workflowRepository;
    private final SagaCommandPublisher commandPublisher;
    @Value("${app.saga.max-recovery-attempts:8}") private int maxRecoveryAttempts;
    @Value("${app.saga.retry-base-seconds:5}") private long retryBaseSeconds;

    /** Starts the saga for a freshly created asynchronous workflow (called inside the order-creation transaction). */
    @Transactional(propagation = Propagation.MANDATORY)
    public OrderWorkflow start(OrderWorkflow workflow, Map<UUID, Integer> quantitiesByProduct, java.math.BigDecimal total) {
        var actions = workflow.startAsync(quantitiesByProduct);
        var saved = workflowRepository.save(workflow);
        commandPublisher.publish(saved, total, actions);
        log.info("Saga started orderId={} sagaId={} reservations={}", saved.getOrderId(), saved.getSagaId(), actions.size());
        return saved;
    }

    /** Applies one participant outcome; duplicates, late events and events for synchronous orders are no-ops. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void handle(UUID orderId, SagaEvent event) {
        var workflow = workflowRepository.findByOrderIdForUpdate(orderId).orElse(null);
        if (workflow == null) { log.warn("Saga event for unknown orderId={} ignored: {}", orderId, event); return; }
        if (workflow.getMode() != WorkflowMode.ASYNCHRONOUS) {
            log.warn("Saga event ignored: orderId={} is a synchronous workflow", orderId);
            return;
        }
        var before = workflow.getProcessingStatus();
        var actions = new ArrayList<>(event.applyTo(workflow));
        persist(workflow, actions);
        log.info("Saga event applied orderId={} sagaId={} event={} status {} -> {} sagaStatus={}", orderId, workflow.getSagaId(),
                event.getClass().getSimpleName(), before, workflow.getProcessingStatus(), workflow.getSagaStatus());
    }

    /**
     * Recovery pass for one stale workflow: apply outcomes found by synchronous reconciliation, then re-send the
     * commands whose outcome is still unknown (participants replay stored outcomes, so resending is safe).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recover(UUID orderId, List<SagaEvent> observations) {
        var workflow = workflowRepository.findByOrderIdForUpdate(orderId).orElse(null);
        if (workflow == null || workflow.getMode() != WorkflowMode.ASYNCHRONOUS || !workflow.getSagaStatus().isActive()) return;
        var actions = new ArrayList<SagaAction>();
        observations.forEach(event -> actions.addAll(event.applyTo(workflow)));
        var emitted = new HashSet<UUID>();
        actions.forEach(a -> emitted.add(a.operationId()));
        workflow.pendingActions().stream().filter(a -> !emitted.contains(a.operationId())).forEach(actions::add);
        workflow.recordRecoveryAttempt(maxRecoveryAttempts, Duration.ofSeconds(retryBaseSeconds));
        persist(workflow, actions);
        log.warn("Saga recovery pass orderId={} sagaId={} status={} sagaStatus={} attempt={} observed={} resent={}",
                orderId, workflow.getSagaId(), workflow.getProcessingStatus(), workflow.getSagaStatus(),
                workflow.getAttemptCount(), observations.size(), actions.stream().filter(SagaAction::isCommand).count());
    }

    private void persist(OrderWorkflow workflow, List<SagaAction> actions) {
        var saved = workflowRepository.save(workflow);
        var order = orderRepository.findById(saved.getOrderId()).orElseThrow();
        for (var action : actions) {
            if (action instanceof SagaAction.ConfirmOrder) {
                order.confirm();
                orderRepository.save(order);
                log.info("Confirmed order {} after payment and inventory commit", order.getId());
            } else if (action instanceof SagaAction.CancelOrder cancel) {
                order.cancel();
                orderRepository.save(order);
                log.info("Cancelled order {} after verified compensation: {}", order.getId(), cancel.reason());
            }
        }
        var commands = actions.stream().filter(SagaAction::isCommand).toList();
        if (!commands.isEmpty()) commandPublisher.publish(saved, order.getTotalAmount(), commands);
    }
}
