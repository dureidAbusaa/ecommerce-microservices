package com.ecommerce.payment.infrastructure.payment;

import com.ecommerce.payment.application.port.PaymentProcessor;
import com.ecommerce.payment.domain.model.Payment;
import org.springframework.stereotype.Component;

@Component
public class MockPaymentProcessor implements PaymentProcessor {
    @Override
    public ProcessingResult process(Payment payment, boolean simulateFailure) {
        String outcome = simulateFailure ? "FAILED" : "SUCCESS";
        return new ProcessingResult(!simulateFailure, "MOCK-" + outcome + "-" + payment.getId());
    }
}
