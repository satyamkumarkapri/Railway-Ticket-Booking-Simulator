package com.railway.payment.outbox;

/**
 * Domain event types emitted via the Transactional Outbox Pattern.
 */
public enum OutboxEventType {
    PAYMENT_INITIATED,
    PAYMENT_SUCCEEDED,
    PAYMENT_FAILED,
    PAYMENT_UNKNOWN,
    REFUND_REQUESTED,
    REFUND_COMPLETED,
    BOOKING_PAYMENT_CONFIRMED,
    BOOKING_COMPENSATION_TRIGGERED
}
