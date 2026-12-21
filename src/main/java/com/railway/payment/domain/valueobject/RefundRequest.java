package com.railway.payment.domain.valueobject;

import com.railway.domain.valueobject.Money;
import com.railway.validation.Contract;

/**
 * Immutable refund request referencing an existing captured {@link PaymentId}.
 */
public record RefundRequest(
        PaymentId paymentId,
        Money requestedAmount,
        IdempotencyKey idempotencyKey,
        boolean partial,
        int hoursBeforeDeparture,
        String reason
) {
    public RefundRequest {
        Contract.requireNonNull(paymentId, "paymentId");
        Contract.requireNonNull(requestedAmount, "requestedAmount");
        Contract.require(requestedAmount.isPositive(), "Refund requestedAmount must be strictly positive");
        Contract.requireNonNull(idempotencyKey, "idempotencyKey");
        Contract.require(hoursBeforeDeparture >= 0, "hoursBeforeDeparture cannot be negative");
        reason = (reason == null || reason.isBlank()) ? "Ticket cancellation" : reason.trim();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private PaymentId paymentId;
        private Money requestedAmount;
        private IdempotencyKey idempotencyKey;
        private boolean partial;
        private int hoursBeforeDeparture = 48;
        private String reason = "Ticket cancellation";

        public Builder paymentId(PaymentId paymentId) {
            this.paymentId = paymentId;
            return this;
        }

        public Builder requestedAmount(Money requestedAmount) {
            this.requestedAmount = requestedAmount;
            return this;
        }

        public Builder idempotencyKey(IdempotencyKey idempotencyKey) {
            this.idempotencyKey = idempotencyKey;
            return this;
        }

        public Builder partial(boolean partial) {
            this.partial = partial;
            return this;
        }

        public Builder hoursBeforeDeparture(int hoursBeforeDeparture) {
            this.hoursBeforeDeparture = hoursBeforeDeparture;
            return this;
        }

        public Builder reason(String reason) {
            this.reason = reason;
            return this;
        }

        public RefundRequest build() {
            IdempotencyKey key = idempotencyKey != null ? idempotencyKey : IdempotencyKey.generate();
            return new RefundRequest(paymentId, requestedAmount, key, partial, hoursBeforeDeparture, reason);
        }
    }
}
