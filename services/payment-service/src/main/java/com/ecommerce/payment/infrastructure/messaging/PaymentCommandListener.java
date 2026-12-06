package com.ecommerce.payment.infrastructure.messaging;

import com.ecommerce.messaging.contract.MessageEnvelope;
import com.ecommerce.messaging.inbox.InboxProcessor;
import com.ecommerce.messaging.outbox.EnvelopeFactory;
import com.ecommerce.messaging.outbox.OutboxService;
import com.ecommerce.payment.application.service.PaymentApplicationService;
import com.ecommerce.payment.domain.enums.PaymentMethod;
import com.ecommerce.payment.domain.enums.PaymentStatus;
import com.ecommerce.payment.domain.exception.InvalidPaymentStateException;
import com.ecommerce.payment.domain.exception.PaymentNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

import static com.ecommerce.messaging.topology.Topology.*;

/** Consumes versioned payment commands; same one-transaction inbox/business/outbox pattern as inventory. */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentCommandListener {
    public record ProcessCommand(BigDecimal amount, String currency, PaymentMethod paymentMethod, boolean simulateFailure) { }
    public record RefundCommand(UUID paymentOperationId) { }
    public record PaymentEvent(UUID paymentOperationId, UUID paymentId, BigDecimal amount, String currency, String reason) { }

    private final PaymentApplicationService service;
    private final InboxProcessor inbox;
    private final OutboxService outbox;
    private final EnvelopeFactory envelopes;

    @RabbitListener(queues = PAYMENT_COMMAND_QUEUE)
    public void onCommand(MessageEnvelope command) {
        try (var ignored = com.ecommerce.messaging.contract.MessageContext.open(command)) {
            handle(command);
        }
    }

    private void handle(MessageEnvelope command) {
        if (command.schemaVersion() != SCHEMA_V1)
            throw new MessageConversionException("Unsupported schema version " + command.schemaVersion());
        log.info("Received payment command type={} messageId={} orderId={} operationId={}",
                command.messageType(), command.messageId(), command.orderId(), command.operationId());
        boolean ran = inbox.process("payment-commands", command, () -> {
            switch (command.messageType()) {
                case CMD_PROCESS_PAYMENT -> process(command);
                case CMD_REFUND_PAYMENT -> refund(command);
                default -> throw new MessageConversionException("Unknown payment command " + command.messageType());
            }
        });
        if (!ran) log.info("Duplicate payment command skipped messageId={}", command.messageId());
    }

    private void process(MessageEnvelope command) {
        var p = envelopes.payload(command, ProcessCommand.class);
        var payment = service.create(command.operationId(), command.orderId(), p.amount(), p.currency(), p.paymentMethod(), p.simulateFailure());
        boolean success = payment.getStatus() == PaymentStatus.SUCCESS;
        var event = new PaymentEvent(command.operationId(), payment.getId(), payment.getAmount(), payment.getCurrency(),
                success ? null : "Payment declined");
        emit(command, success ? EVT_PAYMENT_SUCCEEDED : EVT_PAYMENT_FAILED, success ? "payment.succeeded" : "payment.failed", event);
    }

    private void refund(MessageEnvelope command) {
        var op = envelopes.payload(command, RefundCommand.class).paymentOperationId();
        try {
            var payment = service.refundByOperation(op);
            emit(command, EVT_PAYMENT_REFUNDED, "payment.refunded",
                    new PaymentEvent(op, payment.getId(), payment.getAmount(), payment.getCurrency(), null));
        } catch (PaymentNotFoundException | InvalidPaymentStateException failure) {
            emit(command, EVT_PAYMENT_REFUND_FAILED, "payment.refund-failed", new PaymentEvent(op, null, null, null, failure.getMessage()));
        }
    }

    private void emit(MessageEnvelope command, String type, String routingKey, Object payload) {
        outbox.enqueue(EVENTS, routingKey, envelopes.create(type, command.orderId(), command.sagaId(),
                command.correlationId(), command.operationId(), command.messageId(), payload));
    }
}
