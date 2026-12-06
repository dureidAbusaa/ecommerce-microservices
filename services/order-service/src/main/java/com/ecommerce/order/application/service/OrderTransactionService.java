package com.ecommerce.order.application.service;

import com.ecommerce.messaging.idempotency.IdempotencyService;
import com.ecommerce.order.application.model.*;
import com.ecommerce.order.domain.enums.WorkflowMode;
import com.ecommerce.order.domain.exception.OrderNotFoundException;
import com.ecommerce.order.domain.model.*;
import com.ecommerce.order.domain.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderTransactionService {
    public static final String IDEMPOTENCY_SCOPE = "orders.create";

    public record CreatedOrder(OrderDetails details, boolean replayed) { }

    private final OrderRepository orderRepository;
    private final OrderWorkflowRepository workflowRepository;
    private final IdempotencyService idempotency;
    private final OrderSagaService saga;

    /**
     * Single short transaction: idempotency claim, order, workflow, and (asynchronous mode) the outbox commands that
     * start the saga. Once it commits the order is durable and will be processed even if this process dies.
     */
    @Transactional
    public CreatedOrder createPending(ProcessOrderCommand command, String idempotencyKey, WorkflowMode mode) {
        if (idempotencyKey != null) {
            var claim = idempotency.claim(IDEMPOTENCY_SCOPE, idempotencyKey, fingerprint(command));
            if (claim instanceof IdempotencyService.Claim.Replay replay) {
                var order = orderRepository.findById(replay.resourceId())
                        .orElseThrow(() -> new OrderNotFoundException(replay.resourceId()));
                log.info("Idempotent replay of order creation orderId={}", order.getId());
                return new CreatedOrder(new OrderDetails(order, workflowRepository.findByOrderId(order.getId()).orElse(null)), true);
            }
        }
        var items = command.items().stream()
                .map(item -> OrderItem.create(item.productId(), item.quantity(), item.unitPrice()))
                .toList();
        var order = orderRepository.save(Order.create(command.customerId(), items));
        var workflow = OrderWorkflow.create(order.getId(), mode, command.currency(), command.paymentMethod().name(),
                command.simulatePaymentFailure(), currentCorrelationId());
        if (mode == WorkflowMode.ASYNCHRONOUS) {
            var quantities = new LinkedHashMap<UUID, Integer>();
            command.items().forEach(item -> quantities.merge(item.productId(), item.quantity(), Math::addExact));
            workflow = saga.start(workflow, quantities, order.getTotalAmount());
        } else {
            workflow = workflowRepository.save(workflow);
        }
        if (idempotencyKey != null) idempotency.complete(IDEMPOTENCY_SCOPE, idempotencyKey, order.getId(), null);
        log.info("Created pending order {} for customer {} mode={} sagaId={}", order.getId(), order.getCustomerId(), mode, workflow.getSagaId());
        return new CreatedOrder(new OrderDetails(order, workflow), false);
    }

    /** The HTTP correlation id (if it is a UUID) becomes the saga's persistent correlation id; otherwise the saga id is used. */
    private static UUID currentCorrelationId() {
        String id = com.ecommerce.logging.CorrelationContext.current();
        try { return id == null ? null : UUID.fromString(id); } catch (IllegalArgumentException notUuid) { return null; }
    }

    private static String fingerprint(ProcessOrderCommand c) {
        var sb = new StringBuilder().append(c.customerId()).append('|').append(c.currency()).append('|')
                .append(c.paymentMethod()).append('|').append(c.simulatePaymentFailure());
        c.items().forEach(i -> sb.append('|').append(i.productId()).append(':').append(i.quantity())
                .append(':').append(i.unitPrice().stripTrailingZeros().toPlainString()));
        return IdempotencyService.fingerprint(sb.toString());
    }

    @Transactional
    public OrderWorkflow checkpoint(OrderWorkflow workflow) {
        return workflowRepository.save(workflow);
    }

    @Transactional
    public OrderDetails confirm(UUID orderId, OrderWorkflow workflow) {
        var order = orderRepository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        order.confirm();
        workflow.completed();
        var savedOrder = orderRepository.save(order);
        var savedWorkflow = workflowRepository.save(workflow);
        log.info("Confirmed order {} after payment and inventory commit", orderId);
        return new OrderDetails(savedOrder, savedWorkflow);
    }

    @Transactional
    public OrderDetails cancel(UUID orderId, OrderWorkflow workflow, String reason) {
        var order = orderRepository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        order.cancel();
        workflow.cancelled(reason);
        var savedOrder = orderRepository.save(order);
        var savedWorkflow = workflowRepository.save(workflow);
        log.info("Cancelled order {} after confirmed compensation", orderId);
        return new OrderDetails(savedOrder, savedWorkflow);
    }
}
