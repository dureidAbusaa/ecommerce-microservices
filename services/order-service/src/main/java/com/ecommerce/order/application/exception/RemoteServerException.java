package com.ecommerce.order.application.exception;

public class RemoteServerException extends RuntimeException {
    private final String service;
    private final String operation;
    public RemoteServerException(String service, String operation, int status, Throwable cause) {
        super(service + " returned HTTP " + status + " during " + operation, cause); this.service = service; this.operation = operation;
    }
    public String getService() { return service; }
    public String getOperation() { return operation; }
}
