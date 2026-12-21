package com.railway.payment.payment.service;

import com.railway.payment.domain.model.Payment;

/**
 * Observer Pattern interface notified on significant payment lifecycle transitions.
 */
@FunctionalInterface
public interface PaymentEventListener {
    void onPaymentStateChanged(Payment payment, String eventName);
}
