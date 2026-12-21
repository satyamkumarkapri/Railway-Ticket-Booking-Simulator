package com.railway.payment.saga;

/**
 * Explicit state machine for the distributed Booking + Seat Reservation + Payment saga.
 */
public enum SagaState {
    BOOKING_CREATED,
    SEATS_RESERVED,
    PAYMENT_INITIATED,
    PAYMENT_UNKNOWN_PENDING_RECONCILIATION,
    PAYMENT_VERIFIED,
    BOOKING_CONFIRMED,
    COMPENSATING,
    COMPENSATED_FAILED
}
