package com.railway.infrastructure.persistence.mapper;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.infrastructure.persistence.entity.PaymentEntity;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.TransactionReference;
import org.springframework.stereotype.Component;

import java.util.Currency;

@Component
public class PaymentMapper {

    public Payment toDomain(PaymentEntity entity) {
        Currency currency = Currency.getInstance(entity.getCurrency());
        TransactionReference ref = entity.getTransactionReference() != null
                ? TransactionReference.of(entity.getTransactionReference())
                : null;
        return Payment.rehydrate(
                PaymentId.of(entity.getPaymentId()),
                BookingId.of(entity.getBookingId()),
                Money.ofMinorUnits(entity.getAmountPaise(), currency),
                entity.getPaymentMethod(),
                entity.getMaskedInstrument(),
                IdempotencyKey.of(entity.getIdempotencyKey()),
                entity.getRequestFingerprint(),
                ref,
                entity.getStatus(),
                Money.ofMinorUnits(entity.getRefundedAmountPaise(), currency),
                entity.getFailureReason(),
                entity.getAttemptCount(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public PaymentEntity toNewEntity(Payment payment) {
        return new PaymentEntity(
                payment.getPaymentId().value(),
                payment.getBookingId().value(),
                payment.getAmount().getAmountInPaise(),
                payment.getRefundedAmount().getAmountInPaise(),
                payment.getAmount().getCurrency().getCurrencyCode(),
                payment.getPaymentMethod(),
                payment.getMaskedInstrument(),
                payment.getIdempotencyKey().value(),
                payment.getRequestFingerprint(),
                payment.getTransactionReference() != null ? payment.getTransactionReference().value() : null,
                payment.getStatus(),
                payment.getFailureReason(),
                payment.getAttemptCount(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }
}
