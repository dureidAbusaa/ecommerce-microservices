package com.ecommerce.order.application.port;

import com.ecommerce.order.application.model.PaymentResult;
import com.ecommerce.order.application.model.ProcessPaymentCommand;

import java.util.UUID;

public interface PaymentGateway {
    PaymentResult process(ProcessPaymentCommand command);
    PaymentResult getPayment(UUID paymentId);
    PaymentResult refund(UUID paymentId);
    /** Synchronous reconciliation query by payment operation ID; empty when payment has no such operation. */
    java.util.Optional<PaymentResult> findByOperation(UUID operationId);
}
