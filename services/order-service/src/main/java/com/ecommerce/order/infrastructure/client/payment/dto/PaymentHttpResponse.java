package com.ecommerce.order.infrastructure.client.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentHttpResponse(UUID id, UUID orderId, BigDecimal amount, String currency,
                                  String status, String paymentMethod, String transactionReference,
                                  Instant createdAt, Instant updatedAt) { }
