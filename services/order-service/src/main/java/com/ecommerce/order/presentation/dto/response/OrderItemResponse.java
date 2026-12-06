package com.ecommerce.order.presentation.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemResponse(UUID id, UUID productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {
}
