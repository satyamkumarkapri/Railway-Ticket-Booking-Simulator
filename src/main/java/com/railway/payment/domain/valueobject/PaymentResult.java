package com.railway.payment.domain.valueobject;

import com.railway.payment.domain.model.Payment;
import com.railway.validation.Contract;

/**
 * Outcome snapshot returned by {@code PaymentService} operations.
 */
public record PaymentResult(
        Payment payment,
        String receiptMessage,
        boolean idempotentReplay
) {
    public PaymentResult {
        Contract.requireNonNull(payment, "payment");
        receiptMessage = receiptMessage == null ? "" : receiptMessage;
    }

    public static String formatReceipt(Payment payment, boolean replayed) {
        StringBuilder sb = new StringBuilder();
        sb.append("+--------------------------------------------------------------+\n");
        sb.append("|                  RAILWAY PAYMENT RECEIPT                     |\n");
        sb.append("+--------------------------------------------------------------+\n");
        sb.append(String.format("| Payment ID      : %-42s |%n", payment.getPaymentId()));
        sb.append(String.format("| Booking ID      : %-42s |%n", payment.getBookingId()));
        sb.append(String.format("| Transaction Ref : %-42s |%n",
                payment.getTransactionReference() != null ? payment.getTransactionReference() : "PENDING"));
        sb.append(String.format("| Method          : %-42s |%n", payment.getPaymentMethod()));
        sb.append(String.format("| Instrument      : %-42s |%n", payment.getMaskedInstrument()));
        sb.append(String.format("| Amount          : %-42s |%n", payment.getAmount().format()));
        sb.append(String.format("| Status          : %-42s |%n", payment.getStatus()));
        sb.append(String.format("| Idempotent Key  : %-42s |%n", truncate(payment.getIdempotencyKey().value(), 42)));
        if (replayed) {
            sb.append(String.format("| Replay Notice   : %-42s |%n", "Returned cached result (no double charge)"));
        }
        if (payment.getFailureReason() != null && !payment.getFailureReason().isBlank()) {
            sb.append(String.format("| Failure Reason  : %-42s |%n", truncate(payment.getFailureReason(), 42)));
        }
        sb.append("+--------------------------------------------------------------+");
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
