package com.ecommerce.payment.application.port;

import com.ecommerce.payment.domain.model.Payment;

public interface PaymentProcessor {
    ProcessingResult process(Payment payment, boolean simulateFailure);
    record ProcessingResult(boolean successful, String transactionReference) { }
}
