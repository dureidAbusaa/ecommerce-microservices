package com.ecommerce.order.infrastructure.messaging;

import com.ecommerce.messaging.outbox.EnvelopeFactory;
import com.ecommerce.messaging.outbox.OutboxService;
import com.ecommerce.order.application.port.SagaCommandPublisher;
import com.ecommerce.order.domain.model.OrderWorkflow;
import com.ecommerce.order.domain.model.SagaAction;
import com.ecommerce.order.domain.model.SagaAction.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static com.ecommerce.messaging.topology.Topology.*;

@Component
@RequiredArgsConstructor
public class SagaCommandOutbox implements SagaCommandPublisher {
    public record ReservePayload(UUID productId, int quantity) { }
    public record OperationPayload(UUID reserveOperationId) { }
    public record PaymentPayload(BigDecimal amount, String currency, String paymentMethod, boolean simulateFailure) { }
    public record RefundPayload(UUID paymentOperationId) { }

    private final OutboxService outbox;
    private final EnvelopeFactory envelopes;

    @Override
    public void publish(OrderWorkflow w, BigDecimal total, List<SagaAction> commands) {
        for (var command : commands) {
            switch (command) {
                case ReserveInventory c -> send(INVENTORY_COMMANDS, RK_INVENTORY_RESERVE, CMD_RESERVE_INVENTORY, w, c.operationId(),
                        new ReservePayload(c.productId(), c.quantity()));
                case CommitInventory c -> send(INVENTORY_COMMANDS, RK_INVENTORY_COMMIT, CMD_COMMIT_INVENTORY, w, c.operationId(),
                        new OperationPayload(c.reserveOperationId()));
                case ReleaseInventory c -> send(INVENTORY_COMMANDS, RK_INVENTORY_RELEASE, CMD_RELEASE_INVENTORY, w, c.operationId(),
                        new OperationPayload(c.reserveOperationId()));
                case ProcessPayment c -> send(PAYMENT_COMMANDS, RK_PAYMENT_PROCESS, CMD_PROCESS_PAYMENT, w, c.operationId(),
                        new PaymentPayload(total, w.getCurrency(), w.getPaymentMethod(), w.isSimulatePaymentFailure()));
                case RefundPayment c -> send(PAYMENT_COMMANDS, RK_PAYMENT_REFUND, CMD_REFUND_PAYMENT, w, c.operationId(),
                        new RefundPayload(c.paymentOperationId()));
                default -> { }
            }
        }
    }

    private void send(String exchange, String routingKey, String type, OrderWorkflow w, UUID operationId, Object payload) {
        outbox.enqueue(exchange, routingKey, envelopes.create(type, w.getOrderId(), w.getSagaId(), w.getCorrelationId(), operationId, null, payload));
    }
}
