package com.ecommerce.payment.application.service;

import com.ecommerce.payment.application.port.PaymentProcessor;
import com.ecommerce.messaging.idempotency.IdempotencyService;
import com.ecommerce.payment.domain.enums.PaymentMethod;
import com.ecommerce.payment.domain.enums.PaymentStatus;
import com.ecommerce.payment.domain.exception.InvalidPaymentStateException;
import com.ecommerce.payment.domain.exception.PaymentNotFoundException;
import com.ecommerce.payment.domain.model.Payment;
import com.ecommerce.payment.domain.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentApplicationService {
    private final PaymentRepository repository;
    private final PaymentProcessor processor;
    private final IdempotencyService idempotency;
    private static final String SCOPE = "payment.process";

    @Transactional
    public Payment create(UUID orderId, BigDecimal amount, String currency, PaymentMethod method, boolean simulateFailure) {
        return create(UUID.randomUUID(), orderId, amount, currency, method, simulateFailure);
    }

    /**
     * Idempotent by operationId. The ledger claim serializes concurrent duplicates and rejects a reused operationId
     * carrying a different request; replays return the originally persisted payment (success or failure).
     */
    @Transactional
    public Payment create(UUID operationId, UUID orderId, BigDecimal amount, String currency,
                          PaymentMethod method, boolean simulateFailure) {
        String fingerprint = IdempotencyService.fingerprint(orderId + "|" + amount.stripTrailingZeros().toPlainString()
                + "|" + currency + "|" + method + "|" + simulateFailure);
        var claim = idempotency.claim(SCOPE, operationId.toString(), fingerprint);
        if (claim instanceof IdempotencyService.Claim.Replay) {
            log.info("Replaying stored payment outcome operationId={} orderId={}", operationId, orderId);
            return repository.findByOperationId(operationId).orElseThrow();
        }
        var payment = Payment.create(operationId, orderId, amount, currency, method);
        var result = processor.process(payment, simulateFailure);
        if (result.successful()) payment.markSuccessful(result.transactionReference());
        else payment.markFailed(result.transactionReference());
        var saved = repository.save(payment);
        idempotency.complete(SCOPE, operationId.toString(), saved.getId(), "{\"status\":\"" + saved.getStatus() + "\"}");
        log.info("Processed mock payment {} for order {} operationId={} status={}", saved.getId(), orderId, operationId, saved.getStatus());
        return saved;
    }

    @Transactional(readOnly = true)
    public Payment findByOperationId(UUID operationId) {
        return repository.findByOperationId(operationId).orElseThrow(() -> new PaymentNotFoundException(operationId));
    }

    @Transactional(readOnly = true)
    public Payment findById(UUID id) {
        return repository.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<Payment> findByOrderId(UUID id) {
        return repository.findByOrderId(id);
    }

    /** Refund by payment ID. Idempotent: refunding an already refunded payment returns it unchanged. */
    @Transactional
    public Payment refund(UUID id) {
        var payment = repository.findByIdForUpdate(id).orElseThrow(() -> new PaymentNotFoundException(id));
        return applyRefund(payment);
    }

    /** Refund addressed by the original payment operation; used by the saga. Idempotent and row-locked. */
    @Transactional(noRollbackFor = {PaymentNotFoundException.class, InvalidPaymentStateException.class})
    public Payment refundByOperation(UUID paymentOperationId) {
        var payment = repository.findByOperationIdForUpdate(paymentOperationId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentOperationId));
        return applyRefund(payment);
    }

    private Payment applyRefund(Payment payment) {
        if (payment.getStatus() == PaymentStatus.REFUNDED) return payment;
        payment.refund();
        var saved = repository.save(payment);
        log.info("Refunded mock payment {} orderId={}", saved.getId(), saved.getOrderId());
        return saved;
    }
}
