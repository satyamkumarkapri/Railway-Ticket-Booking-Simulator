package com.railway.payment.domain.valueobject;

import com.railway.domain.valueobject.Money;
import com.railway.validation.Contract;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Exact monetary calculation helpers using {@link BigDecimal} strictly for decimal
 * ratios/percentages, converting cleanly back to Part 1's integer-paise {@link Money}.
 * Never uses {@code double} or {@code float}.
 */
public final class MoneyMath {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private MoneyMath() {
    }

    /**
     * Multiplies a {@link Money} value by a {@link BigDecimal} factor and rounds HALF_UP to nearest paisa.
     */
    public static Money multiply(Money money, BigDecimal factor) {
        Contract.requireNonNull(money, "money");
        Contract.requireNonNull(factor, "factor");
        long paise = BigDecimal.valueOf(money.getAmountInPaise())
                .multiply(factor)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
        return Money.ofMinorUnits(paise, money.getCurrency());
    }

    /**
     * Computes {@code percentage}% of {@code money} (e.g., {@code 10} means 10%) using HALF_UP rounding.
     */
    public static Money percentage(Money money, BigDecimal percent) {
        Contract.requireNonNull(money, "money");
        Contract.requireNonNull(percent, "percent");
        Contract.require(percent.compareTo(BigDecimal.ZERO) >= 0, "percent cannot be negative");
        long paise = BigDecimal.valueOf(money.getAmountInPaise())
                .multiply(percent)
                .divide(HUNDRED, 0, RoundingMode.HALF_UP)
                .longValueExact();
        return Money.ofMinorUnits(paise, money.getCurrency());
    }

    /**
     * Returns the smaller of two same-currency {@link Money} values.
     */
    public static Money min(Money a, Money b) {
        Contract.requireNonNull(a, "a");
        Contract.requireNonNull(b, "b");
        return a.compareTo(b) <= 0 ? a : b;
    }

    /**
     * Returns the larger of two same-currency {@link Money} values.
     */
    public static Money max(Money a, Money b) {
        Contract.requireNonNull(a, "a");
        Contract.requireNonNull(b, "b");
        return a.compareTo(b) >= 0 ? a : b;
    }
}
