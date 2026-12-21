package com.railway.payment.failure;

/**
 * Category B: Programmer errors — violated internal contracts, null arguments,
 * invalid state transitions, or invariant violations. Never retry these.
 */
public sealed interface ProgrammerError extends RailwayPaymentFailure
        permits ProgrammerError.ContractViolation,
                ProgrammerError.InvalidStateTransition,
                ProgrammerError.InvariantViolation {

    record ContractViolation(String message) implements ProgrammerError {
        @Override public String code() { return "CONTRACT_VIOLATION"; }
    }

    record InvalidStateTransition(String message) implements ProgrammerError {
        @Override public String code() { return "INVALID_STATE_TRANSITION"; }
    }

    record InvariantViolation(String message) implements ProgrammerError {
        @Override public String code() { return "INVARIANT_VIOLATION"; }
    }
}
