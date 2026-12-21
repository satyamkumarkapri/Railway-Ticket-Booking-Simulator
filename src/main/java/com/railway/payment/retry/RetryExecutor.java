package com.railway.payment.retry;

import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Supplier;

/**
 * Executes operations under a {@link RetryPolicy}, retrying ONLY transient failures
 * whose remote outcome is definitively NOT unknown.
 * <p>
 * Business failures, programmer errors, open-circuit rejections, and timeouts
 * ({@code isOutcomeUnknown() == true}) are returned immediately without retrying.
 */
public class RetryExecutor {

    private static final Logger log = LoggerFactory.getLogger(RetryExecutor.class);

    private final RetryPolicy policy;

    public RetryExecutor(RetryPolicy policy) {
        this.policy = Contract.requireNonNull(policy, "retryPolicy");
    }

    public <T> Result<T, RailwayPaymentFailure> execute(String operationName,
                                                        Supplier<Result<T, RailwayPaymentFailure>> operation) {
        Contract.requireNonBlank(operationName, "operationName");
        Contract.requireNonNull(operation, "operation");

        long elapsedDelayBudgetMs = 0L;
        long maxBudgetMs = policy.getTotalRetryBudget().toMillis();

        Result<T, RailwayPaymentFailure> lastResult = null;

        for (int attempt = 1; attempt <= policy.getMaxAttempts(); attempt++) {
            lastResult = operation.get();
            if (lastResult.isSuccess()) {
                if (attempt > 1) {
                    log.info("Operation '{}' succeeded on attempt {}/{}",
                            operationName, attempt, policy.getMaxAttempts());
                }
                return lastResult;
            }

            RailwayPaymentFailure failure = ((Result.Failure<T, RailwayPaymentFailure>) lastResult).error();

            // Critical safety rule: NEVER blindly retry when outcome is UNKNOWN or non-retryable!
            if (failure.isOutcomeUnknown() || !failure.isRetryable()) {
                log.warn("Operation '{}' failed without retry on attempt {}: [{}] {} (unknownOutcome={})",
                        operationName, attempt, failure.code(), failure.message(), failure.isOutcomeUnknown());
                return lastResult;
            }

            if (attempt >= policy.getMaxAttempts()) {
                log.warn("Operation '{}' exhausted all {} retry attempts. Last error: [{}] {}",
                        operationName, policy.getMaxAttempts(), failure.code(), failure.message());
                return lastResult;
            }

            long delayMs = policy.computeDelayMillis(attempt);
            if (elapsedDelayBudgetMs + delayMs > maxBudgetMs) {
                log.warn("Operation '{}' stopped retrying: retry budget ({}ms) would be exceeded (next delay={}ms)",
                        operationName, maxBudgetMs, delayMs);
                return lastResult;
            }

            log.info("Operation '{}' hit transient error [{}] on attempt {}/{}. Backing off {}ms before retry",
                    operationName, failure.code(), attempt, policy.getMaxAttempts(), delayMs);
            policy.getSleeper().accept(delayMs);
            elapsedDelayBudgetMs += delayMs;
        }

        return lastResult;
    }

    public RetryPolicy getPolicy() {
        return policy;
    }
}
