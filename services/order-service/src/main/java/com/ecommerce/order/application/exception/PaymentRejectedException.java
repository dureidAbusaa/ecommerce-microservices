package com.ecommerce.order.application.exception;

import java.util.UUID;

public class PaymentRejectedException extends RuntimeException {
    private final UUID orderId;
    public PaymentRejectedException(UUID orderId, String message) { super(message); this.orderId = orderId; }
    public UUID getOrderId() { return orderId; }
}
