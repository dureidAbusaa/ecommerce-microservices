package com.ecommerce.order.application.model;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemCommand(UUID productId, int quantity, BigDecimal unitPrice) { }
