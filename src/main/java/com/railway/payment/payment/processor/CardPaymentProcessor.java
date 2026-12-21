package com.railway.payment.payment.processor;

import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;
import com.railway.validation.Contract;

import java.util.regex.Pattern;

/**
 * Tokenized card processor supporting {@code CREDIT_CARD} and {@code DEBIT_CARD}.
 * Security rule: rejects raw 13-19 digit PANs; accepts only masked/tokenized tokens
 * such as {@code VISA-4242}, {@code MASTERCARD-1234}, or {@code TOK-9988}.
 */
public class CardPaymentProcessor implements PaymentProcessor {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("^[A-Za-z]{2,16}-\\d{4}$");
    private static final Pattern RAW_CARD_DIGITS = Pattern.compile("^\\d{12,19}$");

    private final PaymentMethod cardMethod;

    public CardPaymentProcessor(PaymentMethod cardMethod) {
        Contract.require(cardMethod == PaymentMethod.CREDIT_CARD || cardMethod == PaymentMethod.DEBIT_CARD,
                "CardPaymentProcessor supports only CREDIT_CARD or DEBIT_CARD");
        this.cardMethod = cardMethod;
    }

    @Override
    public PaymentMethod supportedMethod() {
        return cardMethod;
    }

    @Override
    public Result<String, BusinessFailure> validateAndMask(PaymentRequest request) {
        String token = request.paymentDetails().trim();
        String digitsOnly = token.replaceAll("[\\s-]", "");
        if (RAW_CARD_DIGITS.matcher(digitsOnly).matches()) {
            return Result.failure(new BusinessFailure.InvalidPaymentDetails(
                    "Raw card numbers are rejected for security; provide a tokenized descriptor like VISA-4242"));
        }
        if (!TOKEN_PATTERN.matcher(token).matches()) {
            return Result.failure(new BusinessFailure.InvalidPaymentDetails(
                    "Invalid card token format (expected NETWORK-LAST4, e.g. VISA-4242): " + token));
        }
        String[] parts = token.split("-");
        return Result.success(parts[0].toUpperCase() + " ****-" + parts[1]);
    }
}
