package com.railway.infrastructure.persistence.mapper;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.infrastructure.persistence.entity.RefundEntity;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.RefundId;
import com.railway.payment.domain.valueobject.TransactionReference;
import org.springframework.stereotype.Component;

import java.util.Currency;

@Component
public class RefundMapper {

    public Refund toDomain(RefundEntity entity) {
        Currency currency = Currency.getInstance(entity.getCurrency());
        TransactionReference ref = entity.getTransactionReference() != null
                ? TransactionReference.of(entity.getTransactionReference())
                : null;
        return Refund.rehydrate(
                RefundId.of(entity.getRefundId()),
                PaymentId.of(entity.getPaymentId()),
                BookingId.of(entity.getBookingId()),
                IdempotencyKey.of(entity.getIdempotencyKey()),
                entity.getRequestFingerprint(),
                Money.ofMinorUnits(entity.getGrossRequestedPaise(), currency),
                Money.ofMinorUnits(entity.getCancellationChargePaise(), currency),
                Money.ofMinorUnits(entity.getNetRefundPaise(), currency),
                entity.isPartial(),
                entity.getReason(),
                ref,
                entity.getStatus(),
                entity.getFailureReason(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public RefundEntity toNewEntity(Refund refund) {
        return new RefundEntity(
                refund.getRefundId().value(),
                refund.getPaymentId().value(),
                refund.getBookingId().value(),
                refund.getIdempotencyKey().value(),
                refund.getRequestFingerprint(),
                refund.getGrossRequestedAmount().getAmountInPaise(),
                refund.getCancellationCharge().getAmountInPaise(),
                refund.getNetRefundAmount().getAmountInPaise(),
                refund.getGrossRequestedAmount().getCurrency().getCurrencyCode(),
                refund.isPartial(),
                refund.getReason(),
                refund.getTransactionReference() != null ? refund.getTransactionReference().value() : null,
                refund.getStatus(),
                refund.getFailureReason(),
                refund.getCreatedAt(),
                refund.getUpdatedAt()
        );
    }
}
