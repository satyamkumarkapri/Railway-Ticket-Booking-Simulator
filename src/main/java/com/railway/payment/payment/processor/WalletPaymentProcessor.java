package com.railway.payment.payment.processor;

import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;

import java.util.Set;

/**
 * Digital Wallet processor accepting registered wallet provider codes.
 */
public class WalletPaymentProcessor implements PaymentProcessor {

    private static final Set<String> SUPPORTED_WALLETS = Set.of(
            "IRCTC-WALLET", "PAYTM", "PHONEPE", "AMAZONPAY", "MOBIKWIK"
    );

    @Override
    public PaymentMethod supportedMethod() {
        return PaymentMethod.WALLET;
    }

    @Override
    public Result<String, BusinessFailure> validateAndMask(PaymentRequest request) {
        String wallet = request.paymentDetails().trim().toUpperCase();
        if (!SUPPORTED_WALLETS.contains(wallet)) {
            return Result.failure(new BusinessFailure.InvalidPaymentDetails(
                    "Unsupported wallet provider: " + wallet + " (supported: " + SUPPORTED_WALLETS + ")"));
        }
        return Result.success("WALLET:" + wallet);
    }
}
