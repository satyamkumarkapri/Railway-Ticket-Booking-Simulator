package com.railway.payment.payment.processor;

import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;

import java.util.Set;

/**
 * Net Banking processor accepting approved bank codes. Never collects banking passwords.
 */
public class NetBankingPaymentProcessor implements PaymentProcessor {

    private static final Set<String> SUPPORTED_BANKS = Set.of(
            "SBI", "HDFC", "ICICI", "AXIS", "KOTAK", "PNB", "BOB", "CANARA"
    );

    @Override
    public PaymentMethod supportedMethod() {
        return PaymentMethod.NET_BANKING;
    }

    @Override
    public Result<String, BusinessFailure> validateAndMask(PaymentRequest request) {
        String bankCode = request.paymentDetails().trim().toUpperCase();
        if (!SUPPORTED_BANKS.contains(bankCode)) {
            return Result.failure(new BusinessFailure.InvalidPaymentDetails(
                    "Unsupported Net Banking code: " + bankCode + " (supported: " + SUPPORTED_BANKS + ")"));
        }
        return Result.success("NETBANKING:" + bankCode);
    }
}
