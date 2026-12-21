package com.railway.payment.domain.enums;

/**
 * Lifecycle states for a refund operation.
 */
public enum RefundStatus {
    REQUESTED,
    PROCESSING,
    SUCCESS,
    FAILED,
    UNKNOWN;

    public boolean canTransitionTo(RefundStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case REQUESTED -> target == PROCESSING || target == FAILED;
            case PROCESSING -> target == SUCCESS || target == FAILED || target == UNKNOWN;
            case UNKNOWN -> target == SUCCESS || target == FAILED;
            case SUCCESS, FAILED -> false;
        };
    }

    public boolean isTerminal() {
        return this == SUCCESS || this == FAILED;
    }
}
