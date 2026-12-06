package com.ecommerce.order.application.model;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentResult(UUID paymentId, UUID orderId, BigDecimal amount, String currency,
                            PaymentState status, String transactionReference) { }
