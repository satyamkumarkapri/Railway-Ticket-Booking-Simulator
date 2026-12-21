package com.railway.payment.failure;

/**
 * Checked exception representing a transient infrastructure failure (timeout, overload, outage).
 */
public class TransientPaymentException extends Exception {

    private static final long serialVersionUID = 1L;
    private final transient TransientInfrastructureFailure failure;

    public TransientPaymentException(TransientInfrastructureFailure failure) {
        super(failure.code() + ": " + failure.message());
        this.failure = failure;
    }

    public TransientPaymentException(TransientInfrastructureFailure failure, Throwable cause) {
        super(failure.code() + ": " + failure.message(), cause);
        this.failure = failure;
    }

    public TransientInfrastructureFailure getFailure() {
        return failure;
    }
}
