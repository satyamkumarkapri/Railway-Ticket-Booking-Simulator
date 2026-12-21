package com.railway.payment.domain.valueobject;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.validation.Contract;

/**
 * Immutable payment request reusing Part 1's {@link BookingId} and {@link Money}.
 * <p>
 * Security invariant: this object deliberately accepts only non-sensitive tokenized/masked
 * {@code paymentDetails} descriptors (e.g., {@code "alice@upi"}, {@code "VISA-4242"},
 * {@code "HDFC"}, {@code "PAYTM-WALLET"}). It never collects or stores raw card numbers,
 * CVVs, banking passwords, or UPI PINs.
 */
public record PaymentRequest(
        BookingId bookingId,
        Money amount,
        PaymentMethod paymentMethod,
        IdempotencyKey idempotencyKey,
        String paymentDetails
) {
    public PaymentRequest {
        Contract.requireNonNull(bookingId, "bookingId");
        Contract.requireNonNull(amount, "amount");
        Contract.require(amount.isPositive(), "Payment amount must be strictly positive");
        Contract.requireNonNull(paymentMethod, "paymentMethod");
        Contract.requireNonNull(idempotencyKey, "idempotencyKey");
        paymentDetails = Contract.requireNonBlank(paymentDetails, "paymentDetails");
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder pattern for constructing validated {@link PaymentRequest} instances cleanly.
     */
    public static final class Builder {
        private BookingId bookingId;
        private Money amount;
        private PaymentMethod paymentMethod;
        private IdempotencyKey idempotencyKey;
        private String paymentDetails;

        public Builder bookingId(BookingId bookingId) {
            this.bookingId = bookingId;
            return this;
        }

        public Builder amount(Money amount) {
            this.amount = amount;
            return this;
        }

        public Builder paymentMethod(PaymentMethod paymentMethod) {
            this.paymentMethod = paymentMethod;
            return this;
        }

        public Builder idempotencyKey(IdempotencyKey idempotencyKey) {
            this.idempotencyKey = idempotencyKey;
            return this;
        }

        public Builder paymentDetails(String paymentDetails) {
            this.paymentDetails = paymentDetails;
            return this;
        }

        public PaymentRequest build() {
            IdempotencyKey key = idempotencyKey != null ? idempotencyKey : IdempotencyKey.generate();
            return new PaymentRequest(bookingId, amount, paymentMethod, key, paymentDetails);
        }
    }
}
