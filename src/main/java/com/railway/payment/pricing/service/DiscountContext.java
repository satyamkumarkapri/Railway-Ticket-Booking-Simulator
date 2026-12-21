package com.railway.payment.pricing.service;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.valueobject.DiscountLine;
import com.railway.payment.domain.valueobject.MoneyMath;
import com.railway.validation.Contract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Accumulator passed down the Discount Chain of Responsibility.
 * Enforces explicit stacking rules:
 * <ul>
 *     <li>Passenger concession discounts (Student, Senior Citizen) are mutually exclusive.</li>
 *     <li>Total discount can never exceed {@code maxDiscountCap} or the {@code grossFare}
 *         (preventing negative final fares).</li>
 * </ul>
 */
public final class DiscountContext {

    private final FareRequest request;
    private final Money grossFare;
    private final Money maxDiscountCap;
    private final List<DiscountLine> appliedLines = new ArrayList<>();
    private Money totalDiscount = Money.ZERO_INR;
    private boolean concessionApplied = false;

    public DiscountContext(FareRequest request, Money grossFare, Money maxDiscountCap) {
        this.request = Contract.requireNonNull(request, "request");
        this.grossFare = Contract.requireNonNull(grossFare, "grossFare").requireNonNegative("Gross fare");
        this.maxDiscountCap = Contract.requireNonNull(maxDiscountCap, "maxDiscountCap").requireNonNegative("Max discount cap");
    }

    public FareRequest getRequest() {
        return request;
    }

    public Money getGrossFare() {
        return grossFare;
    }

    public Money getRemainingEligibleAmount() {
        Money capRemaining = maxDiscountCap.minus(totalDiscount);
        Money fareRemaining = grossFare.minus(totalDiscount);
        Money minRemaining = MoneyMath.min(capRemaining, fareRemaining);
        return minRemaining.isNegative() ? Money.ZERO_INR : minRemaining;
    }

    public boolean isConcessionApplied() {
        return concessionApplied;
    }

    public Money addDiscount(DiscountLine line, boolean isConcession) {
        Contract.requireNonNull(line, "discountLine");
        Money remaining = getRemainingEligibleAmount();
        if (remaining.isZero() || line.amount().isZero()) {
            return Money.ZERO_INR;
        }
        Money clamped = MoneyMath.min(line.amount(), remaining);
        if (clamped.isZero()) {
            return Money.ZERO_INR;
        }
        appliedLines.add(new DiscountLine(line.code(), line.description(), line.type(), clamped));
        totalDiscount = totalDiscount.plus(clamped);
        if (isConcession) {
            concessionApplied = true;
        }
        return clamped;
    }

    public Money getTotalDiscount() {
        return totalDiscount;
    }

    public List<DiscountLine> getAppliedLines() {
        return Collections.unmodifiableList(appliedLines);
    }
}
