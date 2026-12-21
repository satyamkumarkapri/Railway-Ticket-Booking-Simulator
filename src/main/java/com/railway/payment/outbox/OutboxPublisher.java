package com.railway.payment.outbox;

/**
 * Stable contract for recording and dispatching transactional outbox events.
 */
public interface OutboxPublisher {

    OutboxEvent record(OutboxEventType eventType, String aggregateId, String payload);

    /**
     * Dispatches all pending or retryable failed events to registered consumers.
     *
     * @return number of events successfully published in this pass
     */
    int publishPending();

    void subscribe(EventConsumer consumer);
}
