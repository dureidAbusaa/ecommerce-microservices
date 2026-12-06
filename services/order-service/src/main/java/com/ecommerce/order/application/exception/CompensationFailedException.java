package com.ecommerce.order.application.exception;

import java.util.UUID;

public class CompensationFailedException extends RuntimeException {
    private final UUID orderId;
    public CompensationFailedException(UUID orderId, String message, Throwable cause) { super(message, cause); this.orderId = orderId; }
    public UUID getOrderId() { return orderId; }
}
