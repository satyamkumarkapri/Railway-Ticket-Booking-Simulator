package com.railway.payment.retry;

import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.failure.TransientInfrastructureFailure;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RetryExecutorTest {

    @Test
    void retriesTransientFailureThenSucceedsWithExponentialBackoff() {
        List<Long> recordedDelays = new ArrayList<>();
        RetryPolicy policy = RetryPolicy.builder()
                .maxAttempts(3)
                .initialDelay(Duration.ofMillis(50))
                .backoffMultiplier(2.0)
                .maxDelay(Duration.ofMillis(500))
                .jitterFactor(0.0)
                .totalRetryBudget(Duration.ofMillis(1000))
                .random(new Random(42))
                .sleeper(recordedDelays::add)
                .build();

        RetryExecutor executor = new RetryExecutor(policy);
        AtomicInteger calls = new AtomicInteger();

        Result<String, RailwayPaymentFailure> res = executor.execute("charge", () -> {
            if (calls.incrementAndGet() < 3) {
                return Result.failure(new TransientInfrastructureFailure.GatewayUnavailable("503"));
            }
            return Result.success("OK");
        });

        assertTrue(res.isSuccess());
        assertEquals(3, calls.get());
        assertEquals(List.of(50L, 100L), recordedDelays);
    }

    @Test
    void stopsAfterMaxRetriesExceeded() {
        RetryExecutor executor = new RetryExecutor(RetryPolicy.builder()
                .maxAttempts(3)
                .initialDelay(Duration.ofMillis(10))
                .sleeper(ms -> {})
                .build());
        AtomicInteger calls = new AtomicInteger();

        Result<String, RailwayPaymentFailure> res = executor.execute("charge", () -> {
            calls.incrementAndGet();
            return Result.failure(new TransientInfrastructureFailure.ServiceOverloaded("overloaded"));
        });

        assertTrue(res.isFailure());
        assertEquals(3, calls.get());
    }

    @Test
    void stopsWhenRetryBudgetWouldBeExceeded() {
        RetryExecutor executor = new RetryExecutor(RetryPolicy.builder()
                .maxAttempts(5)
                .initialDelay(Duration.ofMillis(100))
                .backoffMultiplier(2.0)
                .jitterFactor(0.0)
                .totalRetryBudget(Duration.ofMillis(150))
                .sleeper(ms -> {})
                .build());
        AtomicInteger calls = new AtomicInteger();

        executor.execute("charge", () -> {
            calls.incrementAndGet();
            return Result.failure(new TransientInfrastructureFailure.NetworkInterruption("reset"));
        });

        // attempt 1 -> delay 100ms (budget used 100/150) -> attempt 2 -> next delay 200ms > remaining 50ms -> stop!
        assertEquals(2, calls.get());
    }

    @Test
    void neverRetriesPermanentFailureOrUnknownTimeout() {
        RetryExecutor executor = new RetryExecutor(RetryPolicy.builder()
                .maxAttempts(4)
                .initialDelay(Duration.ZERO)
                .sleeper(ms -> {})
                .build());

        AtomicInteger bizCalls = new AtomicInteger();
        executor.execute("biz", () -> {
            bizCalls.incrementAndGet();
            return Result.failure(new BusinessFailure.PaymentRejected("declined"));
        });
        assertEquals(1, bizCalls.get());

        AtomicInteger timeoutCalls = new AtomicInteger();
        executor.execute("timeout", () -> {
            timeoutCalls.incrementAndGet();
            return Result.failure(new TransientInfrastructureFailure.GatewayTimeout("timed out"));
        });
        assertEquals(1, timeoutCalls.get());
    }
}
