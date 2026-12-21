package com.railway.payment.outbox;

import com.railway.payment.domain.enums.OutboxStatus;
import com.railway.validation.Contract;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable event record stored in the transactional outbox table alongside domain changes.
 */
public record OutboxEvent(
        String eventId,
        OutboxEventType eventType,
        String aggregateId,
        String payload,
        Instant createdAt,
        OutboxStatus processingStatus,
        int retryCount,
        String lastError
) {
    public OutboxEvent {
        eventId = Contract.requireNonBlank(eventId, "eventId");
        Contract.requireNonNull(eventType, "eventType");
        aggregateId = Contract.requireNonBlank(aggregateId, "aggregateId");
        payload = Contract.requireNonNull(payload, "payload");
        Contract.requireNonNull(createdAt, "createdAt");
        Contract.requireNonNull(processingStatus, "processingStatus");
        Contract.require(retryCount >= 0, "retryCount cannot be negative");
    }

    public static OutboxEvent pending(OutboxEventType eventType,
                                      String aggregateId,
                                      String payload,
                                      Instant createdAt) {
        return new OutboxEvent(
                "EVT-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(),
                eventType,
                aggregateId,
                payload,
                createdAt,
                OutboxStatus.PENDING,
                0,
                null
        );
    }

    public OutboxEvent markPublished() {
        return new OutboxEvent(eventId, eventType, aggregateId, payload, createdAt,
                OutboxStatus.PUBLISHED, retryCount, null);
    }

    public OutboxEvent markFailed(String error, int maxRetries) {
        int nextRetries = retryCount + 1;
        OutboxStatus nextStatus = nextRetries >= maxRetries ? OutboxStatus.DEAD_LETTER : OutboxStatus.FAILED;
        return new OutboxEvent(eventId, eventType, aggregateId, payload, createdAt,
                nextStatus, nextRetries, error);
    }
}
