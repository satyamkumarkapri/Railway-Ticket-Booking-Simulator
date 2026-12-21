package com.railway.payment.failure;

/**
 * Category A: Expected business outcomes. These are normal domain rejections and must never be retried blindly.
 */
public sealed interface BusinessFailure extends RailwayPaymentFailure
        permits BusinessFailure.InsufficientBalance,
                BusinessFailure.InvalidPaymentDetails,
                BusinessFailure.PaymentRejected,
                BusinessFailure.InvalidCoupon,
                BusinessFailure.BookingNotEligibleForRefund,
                BusinessFailure.IdempotencyConflict,
                BusinessFailure.RefundLimitExceeded,
                BusinessFailure.DuplicateOperation,
                BusinessFailure.PaymentNotFound {

    record InsufficientBalance(String message) implements BusinessFailure {
        @Override public String code() { return "INSUFFICIENT_BALANCE"; }
    }

    record InvalidPaymentDetails(String message) implements BusinessFailure {
        @Override public String code() { return "INVALID_PAYMENT_DETAILS"; }
    }

    record PaymentRejected(String message) implements BusinessFailure {
        @Override public String code() { return "PAYMENT_REJECTED"; }
    }

    record InvalidCoupon(String message) implements BusinessFailure {
        @Override public String code() { return "INVALID_COUPON"; }
    }

    record BookingNotEligibleForRefund(String message) implements BusinessFailure {
        @Override public String code() { return "BOOKING_NOT_ELIGIBLE_FOR_REFUND"; }
    }

    record IdempotencyConflict(String message) implements BusinessFailure {
        @Override public String code() { return "IDEMPOTENCY_CONFLICT"; }
    }

    record RefundLimitExceeded(String message) implements BusinessFailure {
        @Override public String code() { return "REFUND_LIMIT_EXCEEDED"; }
    }

    record DuplicateOperation(String message) implements BusinessFailure {
        @Override public String code() { return "DUPLICATE_OPERATION"; }
    }

    record PaymentNotFound(String message) implements BusinessFailure {
        @Override public String code() { return "PAYMENT_NOT_FOUND"; }
    }
}
