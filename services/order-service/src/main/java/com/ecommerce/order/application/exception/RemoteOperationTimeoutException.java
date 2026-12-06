package com.ecommerce.order.application.exception;

public class RemoteOperationTimeoutException extends RuntimeException {
    private final String service;
    private final String operation;
    public RemoteOperationTimeoutException(String service, String operation, Throwable cause) {
        super("Timed out waiting for " + service + " during " + operation + "; operation outcome is unknown", cause);
        this.service = service; this.operation = operation;
    }
    public String getService() { return service; }
    public String getOperation() { return operation; }
}
