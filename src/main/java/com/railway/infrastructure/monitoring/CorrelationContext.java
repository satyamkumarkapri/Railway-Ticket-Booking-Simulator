package com.railway.infrastructure.monitoring;

import org.slf4j.MDC;

import java.util.UUID;

/**
 * Thread-confined MDC helper for request and correlation IDs across logs, audit trails, and transactions.
 */
public final class CorrelationContext {

    public static final String CORRELATION_ID_KEY = "correlationId";
    public static final String REQUEST_ID_KEY = "requestId";

    private CorrelationContext() {
    }

    public static void init(String correlationId, String requestId) {
        MDC.put(CORRELATION_ID_KEY, (correlationId == null || correlationId.isBlank())
                ? "CORR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()
                : correlationId.trim());
        MDC.put(REQUEST_ID_KEY, (requestId == null || requestId.isBlank())
                ? "REQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()
                : requestId.trim());
    }

    public static String getCorrelationId() {
        String id = MDC.get(CORRELATION_ID_KEY);
        if (id == null) {
            id = "CORR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            MDC.put(CORRELATION_ID_KEY, id);
        }
        return id;
    }

    public static String getRequestId() {
        String id = MDC.get(REQUEST_ID_KEY);
        if (id == null) {
            id = "REQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            MDC.put(REQUEST_ID_KEY, id);
        }
        return id;
    }

    public static void clear() {
        MDC.remove(CORRELATION_ID_KEY);
        MDC.remove(REQUEST_ID_KEY);
    }
}
