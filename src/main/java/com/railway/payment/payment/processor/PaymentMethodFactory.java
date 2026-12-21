package com.railway.payment.payment.processor;

import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.validation.Contract;

import java.util.EnumMap;
import java.util.Map;

/**
 * Factory Method / Registry selecting the appropriate {@link PaymentProcessor}
 * based on {@link PaymentMethod}, keeping {@code PaymentService} decoupled from concrete processors.
 */
public class PaymentMethodFactory {

    private final Map<PaymentMethod, PaymentProcessor> processors = new EnumMap<>(PaymentMethod.class);

    public PaymentMethodFactory() {
        register(new UpiPaymentProcessor());
        register(new CardPaymentProcessor(PaymentMethod.CREDIT_CARD));
        register(new CardPaymentProcessor(PaymentMethod.DEBIT_CARD));
        register(new NetBankingPaymentProcessor());
        register(new WalletPaymentProcessor());
    }

    public static PaymentMethodFactory defaultFactory() {
        return new PaymentMethodFactory();
    }

    public final PaymentMethodFactory register(PaymentProcessor processor) {
        Contract.requireNonNull(processor, "processor");
        processors.put(processor.supportedMethod(), processor);
        return this;
    }

    public PaymentProcessor createProcessor(PaymentMethod method) {
        Contract.requireNonNull(method, "paymentMethod");
        PaymentProcessor processor = processors.get(method);
        if (processor == null) {
            throw new IllegalArgumentException("No PaymentProcessor registered for method: " + method);
        }
        return processor;
    }
}
