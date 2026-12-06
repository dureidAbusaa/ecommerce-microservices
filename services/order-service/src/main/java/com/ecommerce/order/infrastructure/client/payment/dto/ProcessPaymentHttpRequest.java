package com.ecommerce.order.infrastructure.client.payment.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ProcessPaymentHttpRequest(UUID orderId, BigDecimal amount, String currency,
                                        String paymentMethod, boolean simulateFailure, UUID operationId) { }
