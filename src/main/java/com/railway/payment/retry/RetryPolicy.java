package com.railway.payment.retry;

import com.railway.validation.Contract;

import java.time.Duration;
import java.util.Random;
import java.util.function.LongConsumer;

/**
 * Configurable retry policy with exponential backoff, randomized jitter, and a total retry budget.
 * <p>
 * <b>Why uncontrolled retries cause cascading failures:</b>
 * When a payment gateway degrades, naive immediate retries multiply incoming traffic (retry storm),
 * pinning caller threads and exhausting gateway connection pools — turning a brief brownout into
 * a full outage. Exponential backoff + jitter spreads load over time, while a strict retry budget
 * caps total wait time and stops piling pressure onto an unhealthy dependency.
 */
public final class RetryPolicy {

    private final int maxAttempts;
    private final Duration initialDelay;
    private final double backoffMultiplier;
    private final Duration maxDelay;
    private final double jitterFactor;
    private final Duration totalRetryBudget;
    private final Random random;
    private final LongConsumer sleeper;

    private RetryPolicy(Builder builder) {
        this.maxAttempts = builder.maxAttempts;
        this.initialDelay = builder.initialDelay;
        this.backoffMultiplier = builder.backoffMultiplier;
        this.maxDelay = builder.maxDelay;
        this.jitterFactor = builder.jitterFactor;
        this.totalRetryBudget = builder.totalRetryBudget;
        this.random = builder.random;
        this.sleeper = builder.sleeper;
    }

    public static RetryPolicy defaultPolicy() {
        return builder().build();
    }

    public static RetryPolicy noRetry() {
        return builder().maxAttempts(1).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Computes backoff delay in milliseconds for the given 1-based failed attempt number,
     * applying exponential growth, cap, and randomized jitter.
     */
    public long computeDelayMillis(int failedAttempt) {
        Contract.require(failedAttempt >= 1, "failedAttempt must be >= 1");
        long baseMs = initialDelay.toMillis();
        if (baseMs <= 0) {
            return 0L;
        }
        double exp = baseMs * Math.pow(backoffMultiplier, failedAttempt - 1);
        long capped = Math.min((long) Math.min(exp, Long.MAX_VALUE), maxDelay.toMillis());
        if (jitterFactor <= 0.0 || capped == 0L) {
            return capped;
        }
        double jitterRange = capped * jitterFactor;
        double offset = (random.nextDouble() * 2.0 - 1.0) * jitterRange;
        return Math.max(0L, Math.min(maxDelay.toMillis(), Math.round(capped + offset)));
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public Duration getInitialDelay() {
        return initialDelay;
    }

    public double getBackoffMultiplier() {
        return backoffMultiplier;
    }

    public Duration getMaxDelay() {
        return maxDelay;
    }

    public double getJitterFactor() {
        return jitterFactor;
    }

    public Duration getTotalRetryBudget() {
        return totalRetryBudget;
    }

    public LongConsumer getSleeper() {
        return sleeper;
    }

    public static final class Builder {
        private int maxAttempts = 3;
        private Duration initialDelay = Duration.ofMillis(50);
        private double backoffMultiplier = 2.0;
        private Duration maxDelay = Duration.ofMillis(1000);
        private double jitterFactor = 0.25;
        private Duration totalRetryBudget = Duration.ofMillis(2000);
        private Random random = new Random();
        private LongConsumer sleeper = millis -> {
            if (millis > 0) {
                try {
                    Thread.sleep(millis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };

        public Builder maxAttempts(int maxAttempts) {
            Contract.require(maxAttempts >= 1, "maxAttempts must be >= 1");
            this.maxAttempts = maxAttempts;
            return this;
        }

        public Builder initialDelay(Duration initialDelay) {
            Contract.requireNonNull(initialDelay, "initialDelay");
            Contract.require(!initialDelay.isNegative(), "initialDelay cannot be negative");
            this.initialDelay = initialDelay;
            return this;
        }

        public Builder backoffMultiplier(double backoffMultiplier) {
            Contract.require(backoffMultiplier >= 1.0, "backoffMultiplier must be >= 1.0");
            this.backoffMultiplier = backoffMultiplier;
            return this;
        }

        public Builder maxDelay(Duration maxDelay) {
            Contract.requireNonNull(maxDelay, "maxDelay");
            Contract.require(!maxDelay.isNegative(), "maxDelay cannot be negative");
            this.maxDelay = maxDelay;
            return this;
        }

        public Builder jitterFactor(double jitterFactor) {
            Contract.require(jitterFactor >= 0.0 && jitterFactor <= 1.0, "jitterFactor must be in [0.0, 1.0]");
            this.jitterFactor = jitterFactor;
            return this;
        }

        public Builder totalRetryBudget(Duration totalRetryBudget) {
            Contract.requireNonNull(totalRetryBudget, "totalRetryBudget");
            Contract.require(!totalRetryBudget.isNegative(), "totalRetryBudget cannot be negative");
            this.totalRetryBudget = totalRetryBudget;
            return this;
        }

        public Builder random(Random random) {
            this.random = Contract.requireNonNull(random, "random");
            return this;
        }

        public Builder sleeper(LongConsumer sleeper) {
            this.sleeper = Contract.requireNonNull(sleeper, "sleeper");
            return this;
        }

        public RetryPolicy build() {
            return new RetryPolicy(this);
        }
    }
}
