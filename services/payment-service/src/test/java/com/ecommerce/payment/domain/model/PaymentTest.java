package com.ecommerce.payment.domain.model;
import com.ecommerce.payment.domain.enums.*;
import com.ecommerce.payment.domain.exception.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
class PaymentTest {
    @Test void supportsSuccessAndRefund(){var p=Payment.create(UUID.randomUUID(),new BigDecimal("10.00"),"USD",PaymentMethod.MOCK);assertEquals(PaymentStatus.PENDING,p.getStatus());p.markSuccessful("ref");p.refund();assertEquals(PaymentStatus.REFUNDED,p.getStatus());assertThrows(InvalidPaymentStateException.class,p::refund);}
    @Test void supportsFailure(){var p=Payment.create(UUID.randomUUID(),BigDecimal.ONE,"EUR",PaymentMethod.MOCK);p.markFailed("failure");assertEquals(PaymentStatus.FAILED,p.getStatus());assertThrows(InvalidPaymentStateException.class,p::refund);}
    @Test void rejectsInvalidValues(){assertThrows(DomainValidationException.class,()->Payment.create(UUID.randomUUID(),BigDecimal.ZERO,"USD",PaymentMethod.MOCK));assertThrows(DomainValidationException.class,()->Payment.create(UUID.randomUUID(),BigDecimal.ONE,"XXX",PaymentMethod.MOCK));}
}
