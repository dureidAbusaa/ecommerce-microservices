package com.ecommerce.messaging.outbox;

import com.ecommerce.logging.CorrelationContext;
import com.ecommerce.messaging.contract.MessageContext;
import com.ecommerce.messaging.contract.MessageEnvelope;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {
    private final OutboxClaimService claims;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    @Value("${app.outbox.max-attempts:10}") private int maxAttempts;

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:1000}",
            initialDelayString = "${app.outbox.initial-delay-ms:3000}")
    public void publishDueMessages() {
        claims.claimBatch().forEach(this::publish);
    }

    private void publish(OutboxMessageEntity message) {
        MessageEnvelope envelope = null;
        try {
            envelope = objectMapper.readValue(message.getPayload(), MessageEnvelope.class);
        } catch (RuntimeException unreadable) {
            claims.markFailed(message.getId(), "Unreadable envelope: " + unreadable.getMessage(), maxAttempts);
            log.error("Outbox message unreadable messageId={} type={}", message.getId(), message.getMessageType(), unreadable);
            return;
        }
        final var envelopeToSend = envelope;
        try (var ignored = MessageContext.open(envelopeToSend)) {
            try {
                var correlation = new CorrelationData(message.getId().toString());
                rabbitTemplate.convertAndSend(message.getExchangeName(), message.getRoutingKey(), envelopeToSend, amqp -> {
                    amqp.getMessageProperties().setHeader(CorrelationContext.HEADER, envelopeToSend.correlationId().toString());
                    amqp.getMessageProperties().setCorrelationId(envelopeToSend.correlationId().toString());
                    amqp.getMessageProperties().setMessageId(envelopeToSend.messageId().toString());
                    return amqp;
                }, correlation);
                var confirmation = correlation.getFuture().get(5, TimeUnit.SECONDS);
                if (!confirmation.isAck()) throw new IllegalStateException("Broker rejected publication: " + confirmation.getReason());
                if (correlation.getReturned() != null) throw new IllegalStateException("Message was unroutable");
                claims.markPublished(message.getId());
                log.info("Published outbox message messageId={} type={} orderId={} exchange={} routingKey={}",
                        message.getId(), message.getMessageType(), message.getAggregateId(),
                        message.getExchangeName(), message.getRoutingKey());
            } catch (Exception exception) {
                claims.markFailed(message.getId(), exception.getMessage(), maxAttempts);
                log.error("Outbox publication failed messageId={} type={} orderId={} attempt={}",
                        message.getId(), message.getMessageType(), message.getAggregateId(), message.getAttemptCount(), exception);
            }
        }
    }
}
