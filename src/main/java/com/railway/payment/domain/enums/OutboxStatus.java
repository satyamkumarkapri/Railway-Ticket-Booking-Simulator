package com.railway.payment.domain.enums;

/**
 * Delivery processing status of an outbox event.
 */
public enum OutboxStatus {
    PENDING,
    PUBLISHED,
    FAILED,
    DEAD_LETTER
}
