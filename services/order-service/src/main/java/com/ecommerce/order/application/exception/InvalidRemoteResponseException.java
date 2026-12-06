package com.ecommerce.order.application.exception;

public class InvalidRemoteResponseException extends RuntimeException {
    public InvalidRemoteResponseException(String message) { super(message); }
    public InvalidRemoteResponseException(String message, Throwable cause) { super(message, cause); }
}
