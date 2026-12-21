package com.railway.payment.domain.enums;

/**
 * Lifecycle states of a {@code Payment} aggregate with enforced state transitions.
 * <p>
 * Transitions:
 * <ul>
 *     <li>{@code INITIATED -> PROCESSING | SUCCESS | FAILED | UNKNOWN}</li>
 *     <li>{@code PROCESSING -> SUCCESS | FAILED | UNKNOWN}</li>
 *     <li>{@code UNKNOWN -> SUCCESS | FAILED} (after reconciliation)</li>
 *     <li>{@code SUCCESS -> REFUND_PENDING | REFUNDED}</li>
 *     <li>{@code REFUND_PENDING -> REFUNDED | SUCCESS} (if refund fails, payment remains captured)</li>
 *     <li>{@code FAILED, REFUNDED} are terminal states.</li>
 * </ul>
 */
public enum PaymentStatus {
    INITIATED,
    PROCESSING,
    SUCCESS,
    FAILED,
    UNKNOWN,
    REFUND_PENDING,
    REFUNDED;

    public boolean canTransitionTo(PaymentStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case INITIATED -> target == PROCESSING || target == SUCCESS || target == FAILED || target == UNKNOWN;
            case PROCESSING -> target == SUCCESS || target == FAILED || target == UNKNOWN;
            case UNKNOWN -> target == SUCCESS || target == FAILED;
            case SUCCESS -> target == REFUND_PENDING || target == REFUNDED;
            case REFUND_PENDING -> target == REFUNDED || target == SUCCESS;
            case FAILED, REFUNDED -> false;
        };
    }

    public boolean isTerminal() {
        return this == FAILED || this == REFUNDED;
    }

    public boolean isCaptured() {
        return this == SUCCESS || this == REFUND_PENDING || this == REFUNDED;
    }

    public boolean requiresReconciliation() {
        return this == UNKNOWN;
    }
}
