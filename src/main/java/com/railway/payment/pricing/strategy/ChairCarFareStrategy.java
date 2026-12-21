package com.railway.payment.pricing.strategy;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.valueobject.FareClassCode;

import java.math.BigDecimal;

/**
 * AC Chair Car (CC) fare strategy supporting Part 1 daytime trains (Shatabdi, Brindavan).
 */
public final class ChairCarFareStrategy implements FareStrategy {

    private static final BigDecimal MULTIPLIER = new BigDecimal("1.60");
    private static final Money RESERVATION = Money.ofRupees(40);
    private static final BigDecimal TAX_PERCENT = new BigDecimal("5");

    @Override
    public FareClassCode classCode() {
        return FareClassCode.CHAIR_CAR;
    }

    @Override
    public long ratePerKmPaise() {
        return 120L; // ₹1.20 / km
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
