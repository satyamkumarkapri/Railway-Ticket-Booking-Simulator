package com.railway.payment.failure;

/**
 * Unchecked exception representing a programmer error (contract, null, or state-transition bug).
 */
public class PaymentContractException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    private final transient ProgrammerError failure;

    public PaymentContractException(ProgrammerError failure) {
        super(failure.code() + ": " + failure.message());
        this.failure = failure;
    }

    public ProgrammerError getFailure() {
        return failure;
    }
}
