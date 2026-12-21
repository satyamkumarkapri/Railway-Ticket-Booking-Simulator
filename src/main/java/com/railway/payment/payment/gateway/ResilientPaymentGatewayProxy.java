package com.railway.payment.payment.gateway;

import com.railway.payment.circuitbreaker.CircuitBreaker;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

/**
 * Proxy Pattern wrapping any {@link PaymentGateway} with a {@link CircuitBreaker}.
 * <p>
 * Responsibilities:
 * <ul>
 *     <li>Rejects charge/refund requests immediately when the circuit is {@code OPEN}.</li>
 *     <li>Records infrastructure failures (timeout, unavailable) on the circuit breaker.</li>
 *     <li>Does NOT trip the breaker on expected business rejections (insufficient balance, invalid card).</li>
 *     <li>Always permits {@link #verifyTransaction} calls if possible so {@code UNKNOWN} payments
 *         can be reconciled safely.</li>
 * </ul>
 */
public class ResilientPaymentGatewayProxy implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(ResilientPaymentGatewayProxy.class);

    private final PaymentGateway delegate;
    private final CircuitBreaker circuitBreaker;

    public ResilientPaymentGatewayProxy(PaymentGateway delegate, CircuitBreaker circuitBreaker) {
        this.delegate = Contract.requireNonNull(delegate, "delegateGateway");
        this.circuitBreaker = Contract.requireNonNull(circuitBreaker, "circuitBreaker");
    }

    @Override
    public GatewayChargeResponse charge(GatewayChargeRequest request) {
        if (!circuitBreaker.allowRequest()) {
            log.warn("Blocked gateway charge for booking={} — circuit '{}' is {}",
                    request.bookingId(), circuitBreaker.getName(), circuitBreaker.getState());
            return new GatewayChargeResponse(
                    GatewayOutcome.UNAVAILABLE,
                    null,
                    "CIRCUIT_OPEN: Circuit breaker '" + circuitBreaker.getName() + "' is OPEN; call rejected fast",
                    Instant.now()
            );
        }

        GatewayChargeResponse response = delegate.charge(request);
        if (isInfrastructureFailure(response.outcome())) {
            circuitBreaker.recordFailure();
        } else {
            circuitBreaker.recordSuccess();
        }
        return response;
    }

    @Override
    public GatewayChargeResponse verifyTransaction(IdempotencyKey idempotencyKey, TransactionReference reference) {
        // Reconciliation queries are allowed directly so UNKNOWN payments are never trapped.
        return delegate.verifyTransaction(idempotencyKey, reference);
    }

    @Override
    public GatewayRefundResponse refund(GatewayRefundRequest request) {
        if (!circuitBreaker.allowRequest()) {
            log.warn("Blocked gateway refund for payment={} — circuit '{}' is {}",
                    request.paymentId(), circuitBreaker.getName(), circuitBreaker.getState());
            return new GatewayRefundResponse(
                    GatewayOutcome.UNAVAILABLE,
                    null,
                    "CIRCUIT_OPEN: Circuit breaker '" + circuitBreaker.getName() + "' is OPEN; refund rejected fast",
                    Instant.now()
            );
        }

        GatewayRefundResponse response = delegate.refund(request);
        if (isInfrastructureFailure(response.outcome())) {
            circuitBreaker.recordFailure();
        } else {
            circuitBreaker.recordSuccess();
        }
        return response;
    }

    private static boolean isInfrastructureFailure(GatewayOutcome outcome) {
        return outcome == GatewayOutcome.UNAVAILABLE || outcome == GatewayOutcome.TIMEOUT;
    }

    public CircuitBreaker getCircuitBreaker() {
        return circuitBreaker;
    }

    public PaymentGateway getDelegate() {
        return delegate;
    }
}
