package com.ecommerce.logging;

import org.slf4j.MDC;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Correlation identifiers carried in the SLF4J MDC. Every scope restores the previous values when closed. */
public final class CorrelationContext {
    public static final String HEADER = "X-Correlation-ID";
    public static final String CORRELATION_ID = "correlationId";
    public static final String ORDER_ID = "orderId";
    public static final String SAGA_ID = "sagaId";
    public static final String OPERATION_ID = "operationId";
    public static final String MESSAGE_ID = "messageId";

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{7,63}");

    private CorrelationContext() { }

    /** Returns the inbound value if it is a safe token (8-64 chars, no whitespace/control characters), else a new UUID. */
    public static String validOrGenerate(String candidate) {
        return candidate != null && VALID.matcher(candidate).matches() ? candidate : UUID.randomUUID().toString();
    }

    public static String current() { return MDC.get(CORRELATION_ID); }

    /** Opens a scope setting the given non-null entries; close() restores whatever was there before. */
    public static Scope open(Map<String, Object> values) {
        var previous = new LinkedHashMap<String, String>();
        values.forEach((key, value) -> {
            previous.put(key, MDC.get(key));
            if (value == null) MDC.remove(key); else MDC.put(key, value.toString());
        });
        return new Scope(previous);
    }

    public static Scope open(String correlationId) {
        var values = new LinkedHashMap<String, Object>();
        values.put(CORRELATION_ID, correlationId);
        return open(values);
    }

    public static final class Scope implements AutoCloseable {
        private final Map<String, String> previous;
        private Scope(Map<String, String> previous) { this.previous = previous; }

        @Override public void close() {
            previous.forEach((key, value) -> { if (value == null) MDC.remove(key); else MDC.put(key, value); });
        }
    }
}
