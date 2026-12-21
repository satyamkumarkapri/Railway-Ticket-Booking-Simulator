package com.railway.domain.enums;

/**
 * Lifecycle states of a {@code Booking}.
 * <p>
 * Valid transitions:
 * <ul>
 *     <li>{@code PENDING -> CONFIRMED}</li>
 *     <li>{@code PENDING -> FAILED}</li>
 *     <li>{@code PENDING -> CANCELLED}</li>
 *     <li>{@code CONFIRMED -> CANCELLED}</li>
 * </ul>
 * {@code CANCELLED} and {@code FAILED} are terminal states.
 */
public enum BookingStatus {
    PENDING,
    CONFIRMED,
    CANCELLED,
    FAILED;

    public boolean canTransitionTo(BookingStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case PENDING -> target == CONFIRMED || target == FAILED || target == CANCELLED;
            case CONFIRMED -> target == CANCELLED;
            case CANCELLED, FAILED -> false;
        };
    }

    public boolean isActive() {
        return this == PENDING || this == CONFIRMED;
    }
}
