package com.railway.payment.failure;

/**
 * Checked exception representing an expected business failure that callers must handle explicitly.
 */
public class PaymentBusinessException extends Exception {

    private static final long serialVersionUID = 1L;
    private final transient BusinessFailure failure;

    public PaymentBusinessException(BusinessFailure failure) {
        super(failure.code() + ": " + failure.message());
        this.failure = failure;
    }

    public BusinessFailure getFailure() {
        return failure;
    }
}
