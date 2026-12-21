package com.railway.payment.idempotency;

import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.RefundRequest;
import com.railway.validation.Contract;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Generates deterministic SHA-256 fingerprints of logical payment/refund requests
 * to detect idempotency key collisions (same key reused with different payload).
 */
public final class RequestFingerprint {

    private RequestFingerprint() {
    }

    public static String ofPaymentRequest(PaymentRequest request) {
        Contract.requireNonNull(request, "paymentRequest");
        String canonical = String.join("|",
                "PAYMENT",
                request.bookingId().value(),
                String.valueOf(request.amount().getAmountInPaise()),
                request.amount().getCurrency().getCurrencyCode(),
                request.paymentMethod().name(),
                request.paymentDetails()
        );
        return sha256(canonical);
    }

    public static String ofRefundRequest(RefundRequest request) {
        Contract.requireNonNull(request, "refundRequest");
        String canonical = String.join("|",
                "REFUND",
                request.paymentId().value(),
                String.valueOf(request.requestedAmount().getAmountInPaise()),
                request.requestedAmount().getCurrency().getCurrencyCode(),
                String.valueOf(request.partial()),
                String.valueOf(request.hoursBeforeDeparture()),
                request.reason()
        );
        return sha256(canonical);
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 MessageDigest unavailable", ex);
        }
    }
}
