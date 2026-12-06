package com.ecommerce.order.infrastructure.messaging;

import com.ecommerce.messaging.contract.MessageEnvelope;
import com.ecommerce.messaging.inbox.InboxProcessor;
import com.ecommerce.messaging.outbox.EnvelopeFactory;
import com.ecommerce.order.application.model.SagaEvent;
import com.ecommerce.order.application.service.OrderSagaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.stereotype.Component;

import java.util.UUID;

import static com.ecommerce.messaging.topology.Topology.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class SagaEventListener {
    record InventoryEvent(UUID reserveOperationId, UUID reservationId, String reason) { }
    record PaymentEvent(UUID paymentOperationId, UUID paymentId, String reason) { }

    private final InboxProcessor inbox;
    private final OrderSagaService saga;
    private final EnvelopeFactory envelopes;

    @RabbitListener(queues = ORDER_EVENT_QUEUE)
    public void onEvent(MessageEnvelope envelope) {
        try (var ignored = com.ecommerce.messaging.contract.MessageContext.open(envelope)) {
            handle(envelope);
        }
    }

    private void handle(MessageEnvelope envelope) {
        if (envelope.schemaVersion() != SCHEMA_V1)
            throw new MessageConversionException("Unsupported schema version " + envelope.schemaVersion());
        log.info("Received saga event type={} messageId={} orderId={} sagaId={} operationId={}", envelope.messageType(),
                envelope.messageId(), envelope.orderId(), envelope.sagaId(), envelope.operationId());
        var event = translate(envelope);
        boolean ran = inbox.process("order-saga-events", envelope, () -> saga.handle(envelope.orderId(), event));
        if (!ran) log.info("Duplicate saga event skipped messageId={}", envelope.messageId());
    }

    private SagaEvent translate(MessageEnvelope e) {
        return switch (e.messageType()) {
            case EVT_INVENTORY_RESERVED -> { var p = payload(e, InventoryEvent.class); yield new SagaEvent.InventoryReserved(p.reserveOperationId(), p.reservationId()); }
            case EVT_INVENTORY_REJECTED -> { var p = payload(e, InventoryEvent.class); yield new SagaEvent.InventoryRejected(p.reserveOperationId(), p.reason()); }
            case EVT_INVENTORY_COMMITTED -> new SagaEvent.InventoryCommitted(payload(e, InventoryEvent.class).reserveOperationId());
            case EVT_INVENTORY_COMMIT_FAILED -> { var p = payload(e, InventoryEvent.class); yield new SagaEvent.InventoryCommitFailed(p.reserveOperationId(), p.reason()); }
            case EVT_INVENTORY_RELEASED -> new SagaEvent.InventoryReleased(payload(e, InventoryEvent.class).reserveOperationId());
            case EVT_INVENTORY_RELEASE_FAILED -> { var p = payload(e, InventoryEvent.class); yield new SagaEvent.InventoryReleaseFailed(p.reserveOperationId(), p.reason()); }
            case EVT_PAYMENT_SUCCEEDED -> new SagaEvent.PaymentSucceeded(payload(e, PaymentEvent.class).paymentId());
            case EVT_PAYMENT_FAILED -> { var p = payload(e, PaymentEvent.class); yield new SagaEvent.PaymentFailed(p.paymentId(), p.reason()); }
            case EVT_PAYMENT_REFUNDED -> new SagaEvent.PaymentRefunded();
            case EVT_PAYMENT_REFUND_FAILED -> new SagaEvent.PaymentRefundFailed(payload(e, PaymentEvent.class).reason());
            default -> throw new MessageConversionException("Unknown saga event type " + e.messageType());
        };
    }

    private <T> T payload(MessageEnvelope e, Class<T> type) {
        try { return envelopes.payload(e, type); }
        catch (RuntimeException ex) { throw new MessageConversionException("Malformed " + e.messageType() + " payload", ex); }
    }
}
