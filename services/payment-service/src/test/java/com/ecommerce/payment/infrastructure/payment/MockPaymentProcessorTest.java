package com.ecommerce.payment.infrastructure.payment;
import com.ecommerce.payment.domain.enums.PaymentMethod;
import com.ecommerce.payment.domain.model.Payment;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
class MockPaymentProcessorTest {
    private final MockPaymentProcessor processor=new MockPaymentProcessor();
    @Test void outcomesAreDeterministic(){var p=Payment.create(UUID.randomUUID(),BigDecimal.ONE,"USD",PaymentMethod.MOCK);assertTrue(processor.process(p,false).successful());assertFalse(processor.process(p,true).successful());assertEquals(processor.process(p,false).transactionReference(),processor.process(p,false).transactionReference());}
}
