package com.ecommerce.messaging.idempotency;

public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException(String scope, String key) {
        super("Idempotency key '" + key + "' was already used with a different request (" + scope + ")");
    }
}
