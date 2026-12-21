package com.railway.payment.failure;

/**
 * Root sealed interface classifying all Railway Payment failures into three distinct categories:
 * <ol>
 *     <li>{@link BusinessFailure} — expected domain/business rejections (never retry).</li>
 *     <li>{@link TransientInfrastructureFailure} — temporary infrastructure faults (retryable with caution).</li>
 *     <li>{@link ProgrammerError} — contract, null, or invalid-state bugs (fail fast, never retry).</li>
 * </ol>
 */
public sealed interface RailwayPaymentFailure
        permits BusinessFailure, TransientInfrastructureFailure, ProgrammerError {

    String code();

    String message();

    default boolean isRetryable() {
        return false;
    }

    /**
     * Returns {@code true} if the remote operation outcome is uncertain (e.g. network timeout).
     * Callers MUST reconcile status instead of blindly retrying a charge!
     */
    default boolean isOutcomeUnknown() {
        return false;
    }
}
