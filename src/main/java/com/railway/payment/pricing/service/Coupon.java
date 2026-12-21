package com.railway.payment.pricing.service;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.DiscountType;
import com.railway.validation.Contract;

import java.math.BigDecimal;

/**
 * Immutable promotional coupon definition supporting both percentage and fixed-amount discounts.
 */
public record Coupon(
        String code,
        DiscountType type,
        BigDecimal percentageValue,
        Money fixedAmount,
        Money minimumFare,
        Money maximumDiscount,
        boolean singleUse,
        String description
) {
    public Coupon {
        code = Contract.requireNonBlank(code, "coupon code").toUpperCase();
        Contract.requireNonNull(type, "coupon type");
        Contract.requireNonNull(minimumFare, "minimumFare").requireNonNegative("Minimum fare");
        description = Contract.requireNonBlank(description, "coupon description");
        if (type == DiscountType.PERCENTAGE) {
            Contract.requireNonNull(percentageValue, "percentageValue");
            Contract.require(percentageValue.compareTo(BigDecimal.ZERO) > 0
                    && percentageValue.compareTo(new BigDecimal("100")) <= 0,
                    "percentageValue must be in (0, 100]");
        } else {
            Contract.requireNonNull(fixedAmount, "fixedAmount").requireNonNegative("Fixed coupon amount");
            Contract.require(fixedAmount.isPositive(), "Fixed coupon amount must be positive");
        }
        if (maximumDiscount != null) {
            maximumDiscount.requireNonNegative("Maximum discount");
        }
    }

    public static Coupon percentage(String code,
                                    BigDecimal percent,
                                    Money minFare,
                                    Money maxDiscount,
                                    boolean singleUse,
                                    String description) {
        return new Coupon(code, DiscountType.PERCENTAGE, percent, null, minFare, maxDiscount, singleUse, description);
    }

    public static Coupon fixed(String code,
                               Money amount,
                               Money minFare,
                               boolean singleUse,
                               String description) {
        return new Coupon(code, DiscountType.FIXED_AMOUNT, null, amount, minFare, null, singleUse, description);
    }
}
