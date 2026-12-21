package com.railway.payment.payment.gateway;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;

/**
 * Gateway charge request payload (contains only masked/tokenized instrument descriptors).
 */
public record GatewayChargeRequest(
        PaymentId paymentId,
        BookingId bookingId,
        Money amount,
        PaymentMethod method,
        String maskedInstrument,
        IdempotencyKey idempotencyKey
) {
}
