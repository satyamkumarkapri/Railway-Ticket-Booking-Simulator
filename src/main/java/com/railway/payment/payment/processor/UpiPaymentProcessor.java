package com.railway.payment.payment.processor;

import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;

import java.util.regex.Pattern;

/**
 * UPI payment processor validating virtual payment addresses (e.g., {@code alice@oksbi}).
 * Never collects or stores UPI PINs.
 */
public class UpiPaymentProcessor implements PaymentProcessor {

    private static final Pattern UPI_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9]{2,32}$");

    @Override
    public PaymentMethod supportedMethod() {
        return PaymentMethod.UPI;
    }

    @Override
    public Result<String, BusinessFailure> validateAndMask(PaymentRequest request) {
        String handle = request.paymentDetails().trim();
        if (!UPI_PATTERN.matcher(handle).matches()) {
            return Result.failure(new BusinessFailure.InvalidPaymentDetails(
                    "Invalid UPI handle format (expected name@provider): " + handle));
        }
        int at = handle.indexOf('@');
        String masked = (at <= 2 ? handle.charAt(0) + "***" : handle.substring(0, 2) + "***")
                + handle.substring(at);
        return Result.success("UPI:" + masked);
    }
}
