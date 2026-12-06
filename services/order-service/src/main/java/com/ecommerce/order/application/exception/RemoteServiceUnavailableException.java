package com.ecommerce.order.application.exception;

public class RemoteServiceUnavailableException extends RuntimeException {
    private final String service;
    private final String operation;
    public RemoteServiceUnavailableException(String service, String operation, Throwable cause) {
        super(service + " is unavailable during " + operation, cause); this.service = service; this.operation = operation;
    }
    public String getService() { return service; }
    public String getOperation() { return operation; }
}
