package com.railway.payment.failure;

/**
 * Category C: Transient infrastructure failures.
 * Only failures with {@code isRetryable() == true} and {@code isOutcomeUnknown() == false}
 * may be retried automatically. Timeouts carry {@code isOutcomeUnknown() == true} because
 * the gateway may have already captured funds before the connection dropped.
 */
public sealed interface TransientInfrastructureFailure extends RailwayPaymentFailure
        permits TransientInfrastructureFailure.GatewayUnavailable,
                TransientInfrastructureFailure.NetworkInterruption,
                TransientInfrastructureFailure.GatewayTimeout,
                TransientInfrastructureFailure.ServiceOverloaded,
                TransientInfrastructureFailure.CircuitOpen {

    record GatewayUnavailable(String message) implements TransientInfrastructureFailure {
        @Override public String code() { return "GATEWAY_UNAVAILABLE"; }
        @Override public boolean isRetryable() { return true; }
    }

    record NetworkInterruption(String message) implements TransientInfrastructureFailure {
        @Override public String code() { return "NETWORK_INTERRUPTION"; }
        @Override public boolean isRetryable() { return true; }
    }

    record GatewayTimeout(String message) implements TransientInfrastructureFailure {
        @Override public String code() { return "GATEWAY_TIMEOUT"; }
        @Override public boolean isRetryable() { return false; }
        @Override public boolean isOutcomeUnknown() { return true; }
    }

    record ServiceOverloaded(String message) implements TransientInfrastructureFailure {
        @Override public String code() { return "SERVICE_OVERLOADED"; }
        @Override public boolean isRetryable() { return true; }
    }

    record CircuitOpen(String message) implements TransientInfrastructureFailure {
        @Override public String code() { return "CIRCUIT_OPEN"; }
        @Override public boolean isRetryable() { return false; }
    }
}
