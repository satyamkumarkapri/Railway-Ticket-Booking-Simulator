package com.railway.payment.payment.gateway;

import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Realistic, deterministic in-memory payment gateway simulator.
 * <p>
 * Features:
 * <ul>
 *     <li>Deterministic scripted outcomes via {@link #enqueueOutcome(GatewayOutcome)} and
 *         {@link #enqueueRefundOutcome(GatewayOutcome)}.</li>
 *     <li>Configurable {@link FailureInjectionPolicy} (e.g., seeded 30% chaos testing).</li>
 *     <li>Server-side charge ledger keyed by {@link IdempotencyKey} tracking actual funds captured
 *         so automated tests can prove <b>zero duplicate charges</b>.</li>
 *     <li>Realistic timeout simulation: callers can configure whether a timed-out charge
 *         actually succeeded on the gateway side before the response dropped.</li>
 * </ul>
 */
public class SimulatedPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(SimulatedPaymentGateway.class);

    private final Clock clock;
    private final Queue<GatewayOutcome> scriptedChargeOutcomes = new ConcurrentLinkedQueue<>();
    private final Queue<GatewayOutcome> scriptedRefundOutcomes = new ConcurrentLinkedQueue<>();
    private final Map<String, GatewayChargeResponse> ledgerByIdempotencyKey = new ConcurrentHashMap<>();
    private final Map<String, GatewayRefundResponse> refundLedgerByIdempotencyKey = new ConcurrentHashMap<>();
    private final Map<String, GatewayChargeResponse> actualChargesByRef = new ConcurrentHashMap<>();
    private final AtomicInteger gatewayCallCount = new AtomicInteger();
    private final AtomicInteger actualChargeCount = new AtomicInteger();
    private final AtomicInteger actualRefundCount = new AtomicInteger();

    private volatile FailureInjectionPolicy failureInjectionPolicy = FailureInjectionPolicy.alwaysSuccess();
    private volatile boolean timeoutActuallyCaptures = true;

    public SimulatedPaymentGateway() {
        this(Clock.systemUTC());
    }

    public SimulatedPaymentGateway(Clock clock) {
        this.clock = Contract.requireNonNull(clock, "clock");
    }

    public void enqueueOutcome(GatewayOutcome outcome) {
        scriptedChargeOutcomes.add(Contract.requireNonNull(outcome, "outcome"));
    }

    public void enqueueRefundOutcome(GatewayOutcome outcome) {
        scriptedRefundOutcomes.add(Contract.requireNonNull(outcome, "outcome"));
    }

    public void setFailureInjectionPolicy(FailureInjectionPolicy policy) {
        this.failureInjectionPolicy = Contract.requireNonNull(policy, "failureInjectionPolicy");
    }

    public void setTimeoutActuallyCaptures(boolean timeoutActuallyCaptures) {
        this.timeoutActuallyCaptures = timeoutActuallyCaptures;
    }

    public void clearScriptedOutcomes() {
        scriptedChargeOutcomes.clear();
        scriptedRefundOutcomes.clear();
    }

    @Override
    public GatewayChargeResponse charge(GatewayChargeRequest request) {
        Contract.requireNonNull(request, "chargeRequest");
        gatewayCallCount.incrementAndGet();
        Instant now = clock.instant();
        String key = request.idempotencyKey().value();

        // Gateway-side deduplication check
        GatewayChargeResponse existing = ledgerByIdempotencyKey.get(key);
        if (existing != null && existing.outcome() == GatewayOutcome.SUCCESS) {
            log.info("Gateway detected duplicate request for key={}, returning DUPLICATE_REQUEST ref={}",
                    key, existing.transactionReference());
            return new GatewayChargeResponse(
                    GatewayOutcome.DUPLICATE_REQUEST,
                    existing.transactionReference(),
                    "Duplicate request detected; original charge retained",
                    now
            );
        }

        GatewayOutcome outcome = scriptedChargeOutcomes.poll();
        if (outcome == null) {
            outcome = failureInjectionPolicy.nextOutcome();
        }

        TransactionReference ref = TransactionReference.generate("GW");

        return switch (outcome) {
            case SUCCESS -> {
                GatewayChargeResponse response = new GatewayChargeResponse(
                        GatewayOutcome.SUCCESS, ref, "Payment captured successfully by gateway", now);
                ledgerByIdempotencyKey.put(key, response);
                actualChargesByRef.put(ref.value(), response);
                actualChargeCount.incrementAndGet();
                log.info("Gateway CAPTURED {} via {} ref={}", request.amount(), request.method(), ref);
                yield response;
            }
            case TIMEOUT -> {
                // Realistic ambiguity: funds may or may not have been captured before connection dropped!
                if (timeoutActuallyCaptures) {
                    GatewayChargeResponse captured = new GatewayChargeResponse(
                            GatewayOutcome.SUCCESS, ref, "Captured prior to network timeout", now);
                    ledgerByIdempotencyKey.put(key, captured);
                    actualChargesByRef.put(ref.value(), captured);
                    actualChargeCount.incrementAndGet();
                } else {
                    GatewayChargeResponse notCaptured = new GatewayChargeResponse(
                            GatewayOutcome.FAILED_REJECTED, ref, "Gateway did not capture before timeout", now);
                    ledgerByIdempotencyKey.put(key, notCaptured);
                }
                log.warn("Gateway TIMEOUT for key={} ref={} (capturedOnServer={})",
                        key, ref, timeoutActuallyCaptures);
                yield new GatewayChargeResponse(
                        GatewayOutcome.TIMEOUT, ref, "Gateway response timed out; outcome UNKNOWN", now);
            }
            case UNAVAILABLE -> {
                log.warn("Gateway UNAVAILABLE for key={}", key);
                yield new GatewayChargeResponse(
                        GatewayOutcome.UNAVAILABLE, null, "Payment gateway temporarily unavailable", now);
            }
            case FAILED_INSUFFICIENT_BALANCE -> {
                GatewayChargeResponse resp = new GatewayChargeResponse(
                        GatewayOutcome.FAILED_INSUFFICIENT_BALANCE, ref, "Insufficient balance in account", now);
                ledgerByIdempotencyKey.put(key, resp);
                yield resp;
            }
            case FAILED_INVALID_DETAILS -> {
                GatewayChargeResponse resp = new GatewayChargeResponse(
                        GatewayOutcome.FAILED_INVALID_DETAILS, ref, "Invalid payment instrument details", now);
                ledgerByIdempotencyKey.put(key, resp);
                yield resp;
            }
            case FAILED_REJECTED -> {
                GatewayChargeResponse resp = new GatewayChargeResponse(
                        GatewayOutcome.FAILED_REJECTED, ref, "Transaction rejected by issuing bank", now);
                ledgerByIdempotencyKey.put(key, resp);
                yield resp;
            }
            case DUPLICATE_REQUEST -> {
                GatewayChargeResponse resp = existing != null
                        ? existing
                        : new GatewayChargeResponse(
                                GatewayOutcome.DUPLICATE_REQUEST, ref, "Duplicate request acknowledged", now);
                yield resp;
            }
        };
    }

    @Override
    public GatewayChargeResponse verifyTransaction(IdempotencyKey idempotencyKey, TransactionReference reference) {
        Contract.requireNonNull(idempotencyKey, "idempotencyKey");
        gatewayCallCount.incrementAndGet();
        Instant now = clock.instant();

        GatewayChargeResponse recorded = ledgerByIdempotencyKey.get(idempotencyKey.value());
        if (recorded != null) {
            return recorded;
        }
        if (reference != null && actualChargesByRef.containsKey(reference.value())) {
            return actualChargesByRef.get(reference.value());
        }
        return new GatewayChargeResponse(
                GatewayOutcome.FAILED_REJECTED,
                reference,
                "No captured charge found at gateway during reconciliation",
                now
        );
    }

    @Override
    public GatewayRefundResponse refund(GatewayRefundRequest request) {
        Contract.requireNonNull(request, "refundRequest");
        gatewayCallCount.incrementAndGet();
        Instant now = clock.instant();
        String key = request.idempotencyKey().value();

        GatewayRefundResponse existing = refundLedgerByIdempotencyKey.get(key);
        if (existing != null && existing.outcome() == GatewayOutcome.SUCCESS) {
            return new GatewayRefundResponse(
                    GatewayOutcome.DUPLICATE_REQUEST,
                    existing.refundReference(),
                    "Duplicate refund request; original refund retained",
                    now
            );
        }

        GatewayOutcome outcome = scriptedRefundOutcomes.poll();
        if (outcome == null) {
            outcome = GatewayOutcome.SUCCESS;
        }
        TransactionReference ref = TransactionReference.generate("RFDGW");

        return switch (outcome) {
            case SUCCESS -> {
                GatewayRefundResponse resp = new GatewayRefundResponse(
                        GatewayOutcome.SUCCESS, ref, "Refund processed by gateway", now);
                refundLedgerByIdempotencyKey.put(key, resp);
                actualRefundCount.incrementAndGet();
                log.info("Gateway REFUNDED {} for payment={} ref={}",
                        request.netRefundAmount(), request.paymentId(), ref);
                yield resp;
            }
            case TIMEOUT -> {
                log.warn("Gateway REFUND TIMEOUT for refund={} ref={}", request.refundId(), ref);
                yield new GatewayRefundResponse(
                        GatewayOutcome.TIMEOUT, ref, "Refund request timed out; outcome UNKNOWN", now);
            }
            case UNAVAILABLE -> new GatewayRefundResponse(
                    GatewayOutcome.UNAVAILABLE, null, "Gateway unavailable for refund", now);
            default -> new GatewayRefundResponse(
                    outcome, ref, "Refund rejected by gateway: " + outcome, now);
        };
    }

    public int getGatewayCallCount() {
        return gatewayCallCount.get();
    }

    public int getActualChargeCount() {
        return actualChargeCount.get();
    }

    public int getActualRefundCount() {
        return actualRefundCount.get();
    }

    public int getDistinctCapturedKeysCount() {
        return (int) ledgerByIdempotencyKey.values().stream()
                .filter(r -> r.outcome() == GatewayOutcome.SUCCESS)
                .count();
    }
}
