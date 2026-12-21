package com.railway.payment.pricing.strategy;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.valueobject.FareClassCode;

import java.math.BigDecimal;

/**
 * Sleeper (SL) class fare strategy: baseline 1.0x multiplier, ₹20 reservation fee, exempt from GST.
 */
public final class SleeperFareStrategy implements FareStrategy {

    private static final BigDecimal MULTIPLIER = new BigDecimal("1.00");
    private static final Money RESERVATION = Money.ofRupees(20);
    private static final BigDecimal TAX_PERCENT = BigDecimal.ZERO;

    @Override
    public FareClassCode classCode() {
        return FareClassCode.SLEEPER;
    }

    @Override
    public long ratePerKmPaise() {
        return 75L; // ₹0.75 / km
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
