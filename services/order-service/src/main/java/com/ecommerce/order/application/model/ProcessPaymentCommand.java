package com.ecommerce.order.application.model;

import java.math.BigDecimal;
import java.util.UUID;

public record ProcessPaymentCommand(UUID operationId, UUID orderId, BigDecimal amount, String currency,
                                    PaymentMethod paymentMethod, boolean simulateFailure) { }
