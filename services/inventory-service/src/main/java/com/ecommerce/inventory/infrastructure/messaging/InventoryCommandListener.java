package com.ecommerce.inventory.infrastructure.messaging;

import com.ecommerce.inventory.application.service.InventoryApplicationService;
import com.ecommerce.inventory.application.service.InventoryApplicationService.ReserveOutcome;
import com.ecommerce.inventory.domain.exception.InvalidReservationStateException;
import com.ecommerce.inventory.domain.exception.ReservationNotFoundException;
import com.ecommerce.messaging.contract.MessageEnvelope;
import com.ecommerce.messaging.inbox.InboxProcessor;
import com.ecommerce.messaging.outbox.EnvelopeFactory;
import com.ecommerce.messaging.outbox.OutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.stereotype.Component;

import java.util.UUID;

import static com.ecommerce.messaging.topology.Topology.*;

/**
 * Consumes versioned inventory commands. Each message runs in ONE local transaction: inbox dedupe, stock change,
 * ledger update and the reply event in the outbox. Business outcomes (including rejection) become events; only
 * unexpected failures raise, which triggers bounded retries and finally the DLQ.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InventoryCommandListener {
    public record ReserveCommand(UUID productId, int quantity) { }
    public record OperationCommand(UUID reserveOperationId) { }
    public record ReservedEvent(UUID reserveOperationId, UUID reservationId, UUID productId, int quantity) { }
    public record RejectedEvent(UUID reserveOperationId, UUID productId, String reason) { }
    public record StateEvent(UUID reserveOperationId, UUID reservationId, String reason) { }

    private final InventoryApplicationService service;
    private final InboxProcessor inbox;
    private final OutboxService outbox;
    private final EnvelopeFactory envelopes;

    @RabbitListener(queues = INVENTORY_COMMAND_QUEUE)
    public void onCommand(MessageEnvelope command) {
        try (var ignored = com.ecommerce.messaging.contract.MessageContext.open(command)) {
            handle(command);
        }
    }

    private void handle(MessageEnvelope command) {
        if (command.schemaVersion() != SCHEMA_V1)
            throw new MessageConversionException("Unsupported schema version " + command.schemaVersion());
        log.info("Received inventory command type={} messageId={} orderId={} operationId={}",
                command.messageType(), command.messageId(), command.orderId(), command.operationId());
        boolean ran = inbox.process("inventory-commands", command, () -> {
            switch (command.messageType()) {
                case CMD_RESERVE_INVENTORY -> reserve(command);
                case CMD_COMMIT_INVENTORY -> commit(command);
                case CMD_RELEASE_INVENTORY -> release(command);
                default -> throw new MessageConversionException("Unknown inventory command " + command.messageType());
            }
        });
        if (!ran) log.info("Duplicate inventory command skipped messageId={}", command.messageId());
    }

    private void reserve(MessageEnvelope command) {
        var payload = envelopes.payload(command, ReserveCommand.class);
        var outcome = service.reserve(command.operationId(), payload.productId(), command.orderId(), payload.quantity());
        if (outcome instanceof ReserveOutcome.Reserved reserved) {
            var r = reserved.reservation();
            emit(command, EVT_INVENTORY_RESERVED, "inventory.reserved",
                    new ReservedEvent(command.operationId(), r.getId(), payload.productId(), r.getQuantity()));
        } else {
            var rejected = (ReserveOutcome.Rejected) outcome;
            emit(command, EVT_INVENTORY_REJECTED, "inventory.rejected",
                    new RejectedEvent(command.operationId(), payload.productId(), rejected.reason()));
        }
    }

    private void commit(MessageEnvelope command) {
        var op = envelopes.payload(command, OperationCommand.class).reserveOperationId();
        try {
            var r = service.commitByOperation(op);
            emit(command, EVT_INVENTORY_COMMITTED, "inventory.committed", new StateEvent(op, r.getId(), null));
        } catch (ReservationNotFoundException | InvalidReservationStateException failure) {
            emit(command, EVT_INVENTORY_COMMIT_FAILED, "inventory.commit-failed", new StateEvent(op, null, failure.getMessage()));
        }
    }

    private void release(MessageEnvelope command) {
        var op = envelopes.payload(command, OperationCommand.class).reserveOperationId();
        try {
            var released = service.releaseByOperation(op);
            emit(command, EVT_INVENTORY_RELEASED, "inventory.released",
                    new StateEvent(op, released.map(r -> r.getId()).orElse(null), null));
        } catch (InvalidReservationStateException failure) {
            emit(command, EVT_INVENTORY_RELEASE_FAILED, "inventory.release-failed", new StateEvent(op, null, failure.getMessage()));
        }
    }

    private void emit(MessageEnvelope command, String type, String routingKey, Object payload) {
        var event = envelopes.create(type, command.orderId(), command.sagaId(), command.correlationId(), command.operationId(), command.messageId(), payload);
        outbox.enqueue(EVENTS, routingKey, event);
    }
}
