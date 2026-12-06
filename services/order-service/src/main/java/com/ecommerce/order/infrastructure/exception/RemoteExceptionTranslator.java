package com.ecommerce.order.infrastructure.exception;

import com.ecommerce.order.application.exception.*;
import feign.FeignException;
import feign.RetryableException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;

public final class RemoteExceptionTranslator {
    private RemoteExceptionTranslator() { }

    public static RuntimeException translate(String service, String operation, FeignException exception) {
        if (isTimeout(exception)) return new RemoteOperationTimeoutException(service, operation, exception);
        if (isConnectionFailure(exception)) return new RemoteServiceUnavailableException(service, operation, exception);
        if (exception.status() >= 500) return new RemoteServerException(service, operation, exception.status(), exception);
        return new InvalidRemoteResponseException(service + " rejected an unexpected request during " + operation
                + " with HTTP " + exception.status(), exception);
    }

    private static boolean isTimeout(Throwable value) {
        for (Throwable current = value; current != null; current = current.getCause()) {
            if (current instanceof SocketTimeoutException || current.getClass().getSimpleName().contains("Timeout")) return true;
        }
        return false;
    }

    private static boolean isConnectionFailure(Throwable value) {
        for (Throwable current = value; current != null; current = current.getCause()) {
            if (current instanceof ConnectException) return true;
        }
        return value instanceof RetryableException;
    }
}
