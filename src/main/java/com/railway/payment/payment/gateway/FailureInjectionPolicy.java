package com.railway.payment.payment.gateway;

import com.railway.validation.Contract;

import java.util.Random;

/**
 * Pluggable failure injection policy for chaos testing payment flows deterministically.
 */
@FunctionalInterface
public interface FailureInjectionPolicy {

    GatewayOutcome nextOutcome();

    static FailureInjectionPolicy alwaysSuccess() {
        return () -> GatewayOutcome.SUCCESS;
    }

    /**
     * Deterministic seeded chaos policy simulating a configurable failure rate
     * (e.g., 0.30 = 30%) distributed evenly across gateway rejection, timeout,
     * and temporary infrastructure unavailability.
     */
    static FailureInjectionPolicy seededChaos(long seed, double failureRate) {
        Contract.require(failureRate >= 0.0 && failureRate <= 1.0,
                "failureRate must be in [0.0, 1.0]");
        Random random = new Random(seed);
        return () -> {
            double roll = random.nextDouble();
            if (roll >= failureRate) {
                return GatewayOutcome.SUCCESS;
            }
            double bucket = roll / failureRate;
            if (bucket < 1.0 / 3.0) {
                return GatewayOutcome.FAILED_REJECTED;
            }
            if (bucket < 2.0 / 3.0) {
                return GatewayOutcome.TIMEOUT;
            }
            return GatewayOutcome.UNAVAILABLE;
        };
    }
}
