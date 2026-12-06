package com.ecommerce.order.infrastructure.client.payment;

import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.util.Optional;

import com.ecommerce.order.application.exception.InvalidRemoteResponseException;
import com.ecommerce.order.application.model.*;
import com.ecommerce.order.application.port.PaymentGateway;
import com.ecommerce.order.infrastructure.client.payment.dto.*;
import com.ecommerce.order.infrastructure.exception.RemoteExceptionTranslator;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class PaymentGatewayAdapter implements PaymentGateway {
    private final PaymentFeignClient client;

    @Override
    @CircuitBreaker(name = "payment") @Bulkhead(name = "payment")
    public PaymentResult process(ProcessPaymentCommand command) {
        try {
            return map(client.process(new ProcessPaymentHttpRequest(command.orderId(), command.amount(), command.currency(),
                    command.paymentMethod().name(), command.simulateFailure(), command.operationId())), "process");
        } catch (FeignException exception) {
            throw RemoteExceptionTranslator.translate("payment-service", "process", exception);
        }
    }

    @Override @Retry(name = "paymentLookup") @CircuitBreaker(name = "payment") @Bulkhead(name = "payment")
    public PaymentResult getPayment(UUID id) {
        try { return map(client.getPayment(id), "lookup"); }
        catch (FeignException exception) { throw RemoteExceptionTranslator.translate("payment-service", "lookup", exception); }
    }

    @Override @Retry(name = "paymentLookup") @CircuitBreaker(name = "payment") @Bulkhead(name = "payment")
    public Optional<PaymentResult> findByOperation(UUID operationId) {
        try { return Optional.of(map(client.getByOperation(operationId), "operation lookup")); }
        catch (FeignException exception) {
            if (exception.status() == 404) return Optional.empty();
            throw RemoteExceptionTranslator.translate("payment-service", "operation lookup", exception);
        }
    }

    // Refund is idempotent in payment-service (already-refunded returns the refunded payment), so it is safe to retry.
    @Override @Retry(name = "paymentLookup") @CircuitBreaker(name = "payment") @Bulkhead(name = "payment")
    public PaymentResult refund(UUID id) {
        try { return map(client.refund(id), "refund"); }
        catch (FeignException exception) { throw RemoteExceptionTranslator.translate("payment-service", "refund", exception); }
    }

    private PaymentResult map(PaymentHttpResponse response, String operation) {
        try {
            if (response == null || response.id() == null || response.orderId() == null || response.amount() == null
                    || response.currency() == null || response.status() == null)
                throw new InvalidRemoteResponseException("Payment returned an incomplete " + operation + " response");
            return new PaymentResult(response.id(), response.orderId(), response.amount(), response.currency(),
                    PaymentState.valueOf(response.status()), response.transactionReference());
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new InvalidRemoteResponseException("Payment returned an invalid " + operation + " response", exception);
        }
    }
}
