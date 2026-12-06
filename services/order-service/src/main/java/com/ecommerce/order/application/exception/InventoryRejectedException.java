package com.ecommerce.order.application.exception;

public class InventoryRejectedException extends RuntimeException {
    public InventoryRejectedException(String message) { super(message); }
}
