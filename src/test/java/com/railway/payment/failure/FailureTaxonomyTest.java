package com.railway.payment.failure;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FailureTaxonomyTest {

    @Test
    void classifiesAllThreeFailureCategoriesExhaustively() {
        RailwayPaymentFailure[] failures = {
                new BusinessFailure.InsufficientBalance("low funds"),
                new BusinessFailure.InvalidCoupon("expired"),
                new TransientInfrastructureFailure.GatewayUnavailable("503"),
                new TransientInfrastructureFailure.GatewayTimeout("timeout"),
                new ProgrammerError.InvalidStateTransition("bad transition")
        };

        for (RailwayPaymentFailure f : failures) {
            String bucket = switch (f) {
                case BusinessFailure b -> "BUSINESS";
                case TransientInfrastructureFailure t -> "TRANSIENT";
                case ProgrammerError p -> "PROGRAMMER";
            };
            assertNotNull(bucket);
            assertNotNull(f.code());
        }

        assertTrue(new TransientInfrastructureFailure.GatewayUnavailable("down").isRetryable());
        assertFalse(new TransientInfrastructureFailure.GatewayTimeout("timeout").isRetryable());
        assertTrue(new TransientInfrastructureFailure.GatewayTimeout("timeout").isOutcomeUnknown());
        assertFalse(new BusinessFailure.PaymentRejected("rejected").isRetryable());
        assertFalse(new ProgrammerError.ContractViolation("null").isRetryable());
    }

    @Test
    void supportsResultFunctionalCompositionAndTypedExceptions() {
        Result<Integer, BusinessFailure> ok = Result.<Integer, BusinessFailure>success(10)
                .map(x -> x * 2)
                .flatMap(x -> Result.success(x + 5));
        assertEquals(Integer.valueOf(25), ok.fold(v -> v, e -> -1));

        PaymentBusinessException bizEx = new PaymentBusinessException(new BusinessFailure.InvalidCoupon("bad"));
        TransientPaymentException infraEx = new TransientPaymentException(
                new TransientInfrastructureFailure.ServiceOverloaded("busy"));
        PaymentContractException progEx = new PaymentContractException(
                new ProgrammerError.InvariantViolation("broken"));

        assertInstanceOf(Exception.class, bizEx);
        assertInstanceOf(Exception.class, infraEx);
        assertInstanceOf(RuntimeException.class, progEx);
    }
}
