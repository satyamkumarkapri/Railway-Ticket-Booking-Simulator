package com.railway.payment.pricing.strategy;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.valueobject.FareClassCode;

import java.math.BigDecimal;

/**
 * General (Unreserved) class fare strategy: lowest rate, no reservation fee, exempt from GST.
 */
public final class GeneralFareStrategy implements FareStrategy {

    private static final BigDecimal MULTIPLIER = new BigDecimal("0.60");
    private static final Money RESERVATION = Money.ZERO_INR;
    private static final BigDecimal TAX_PERCENT = BigDecimal.ZERO;

    @Override
    public FareClassCode classCode() {
        return FareClassCode.GENERAL;
    }

    @Override
    public long ratePerKmPaise() {
        return 45L; // ₹0.45 / km
    }

    @Override
    public BigDecimal classMultiplier() {
        return MULTIPLIER;
    }

    @Override
    public Money reservationCharge() {
        return RESERVATION;
    }

    @Override
    public BigDecimal taxPercentage() {
        return TAX_PERCENT;
    }
}
