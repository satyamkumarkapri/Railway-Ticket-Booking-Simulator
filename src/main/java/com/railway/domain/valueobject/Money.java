package com.railway.domain.valueobject;

import com.railway.exception.InvalidMoneyOperationException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Currency;
import java.util.List;
import java.util.Objects;

/**
 * Immutable Value Object representing a monetary amount stored strictly as minor units
 * ({@code long} paise for INR).
 * <p>
 * <b>Why floating-point arithmetic is unsuitable for railway fares:</b>
 * IEEE-754 {@code double}/{@code float} cannot represent many decimal fractions exactly
 * (for example, {@code 0.1 + 0.2 == 0.30000000000000004}). Across thousands of ticket fares,
 * taxes, and refunds, rounding errors accumulate and corrupt financial reconciliation.
 * Storing ₹250.50 as {@code 25050L} paise guarantees exact integer arithmetic.
 * <p>
 * Class invariants:
 * <ul>
 *     <li>{@code currency} is never null.</li>
 *     <li>All operations enforce currency compatibility.</li>
 *     <li>Instances are deeply immutable; arithmetic returns new {@code Money} objects.</li>
 * </ul>
 */
public final class Money implements Comparable<Money> {

    public static final Currency INR = Currency.getInstance("INR");
    public static final Money ZERO_INR = new Money(0L, INR);

    private final long amountInPaise;
    private final Currency currency;

    private Money(long amountInPaise, Currency currency) {
        if (currency == null) {
            throw new InvalidMoneyOperationException("Currency must not be null");
        }
        this.amountInPaise = amountInPaise;
        this.currency = currency;
    }

    /**
     * Creates a {@code Money} instance in INR from exact paise.
     */
    public static Money ofPaise(long paise) {
        return new Money(paise, INR);
    }

    /**
     * Creates a {@code Money} instance in the specified currency from minor units.
     */
    public static Money ofMinorUnits(long minorUnits, Currency currency) {
        return new Money(minorUnits, currency);
    }

    /**
     * Creates a {@code Money} instance in INR from whole rupees and paise (0..99).
     */
    public static Money ofRupees(long rupees, int paise) {
        if (paise < 0 || paise >= 100) {
            throw new InvalidMoneyOperationException("Paise must be between 0 and 99, got: " + paise);
        }
        try {
            long total = Math.addExact(Math.multiplyExact(rupees, 100L), rupees < 0 ? -paise : paise);
            return new Money(total, INR);
        } catch (ArithmeticException ex) {
            throw new InvalidMoneyOperationException("Money amount overflow", ex);
        }
    }

    /**
     * Creates a {@code Money} instance in INR from whole rupees.
     */
    public static Money ofRupees(long rupees) {
        return ofRupees(rupees, 0);
    }

    /**
     * Creates a non-negative {@code Money} value in INR from exact paise.
     */
    public static Money nonNegativePaise(long paise) {
        if (paise < 0) {
            throw new InvalidMoneyOperationException("Fare/money amount cannot be negative: " + paise + " paise");
        }
        return new Money(paise, INR);
    }

    /**
     * Returns zero money for the given currency.
     */
    public static Money zero(Currency currency) {
        return new Money(0L, currency);
    }

    public long getAmountInPaise() {
        return amountInPaise;
    }

    public Currency getCurrency() {
        return currency;
    }

    public boolean isZero() {
        return amountInPaise == 0L;
    }

    public boolean isPositive() {
        return amountInPaise > 0L;
    }

    public boolean isNegative() {
        return amountInPaise < 0L;
    }

    /**
     * Validates that this {@code Money} value is not negative.
     */
    public Money requireNonNegative(String label) {
        if (amountInPaise < 0) {
            throw new InvalidMoneyOperationException(label + " cannot be negative: " + format());
        }
        return this;
    }

    /**
     * Adds another {@code Money} amount of the same currency.
     */
    public Money plus(Money other) {
        assertSameCurrency(other);
        try {
            return new Money(Math.addExact(this.amountInPaise, other.amountInPaise), this.currency);
        } catch (ArithmeticException ex) {
            throw new InvalidMoneyOperationException("Money addition overflow", ex);
        }
    }

    /**
     * Subtracts another {@code Money} amount of the same currency.
     */
    public Money minus(Money other) {
        assertSameCurrency(other);
        try {
            return new Money(Math.subtractExact(this.amountInPaise, other.amountInPaise), this.currency);
        } catch (ArithmeticException ex) {
            throw new InvalidMoneyOperationException("Money subtraction overflow", ex);
        }
    }

    /**
     * Subtracts another {@code Money} amount and rejects negative results.
     */
    public Money minusNonNegative(Money other) {
        Money result = minus(other);
        return result.requireNonNegative("Result of subtraction");
    }

    /**
     * Multiplies this {@code Money} amount by an integer multiplier.
     */
    public Money times(long multiplier) {
        try {
            return new Money(Math.multiplyExact(this.amountInPaise, multiplier), this.currency);
        } catch (ArithmeticException ex) {
            throw new InvalidMoneyOperationException("Money multiplication overflow", ex);
        }
    }

    /**
     * Evenly allocates this amount across {@code parts} buckets without losing or creating a single paisa.
     * Any remainder is distributed one paisa at a time starting from the first bucket.
     *
     * @param parts number of equal shares (must be positive)
     * @return immutable list of {@code parts} Money values whose sum equals {@code this}
     */
    public List<Money> allocate(int parts) {
        if (parts <= 0) {
            throw new InvalidMoneyOperationException("Allocation parts must be positive, got: " + parts);
        }
        long baseShare = amountInPaise / parts;
        long remainder = Math.abs(amountInPaise % parts);
        long adjustment = amountInPaise >= 0 ? 1L : -1L;

        List<Money> allocations = new ArrayList<>(parts);
        for (int i = 0; i < parts; i++) {
            long share = baseShare + (i < remainder ? adjustment : 0L);
            allocations.add(new Money(share, currency));
        }
        return Collections.unmodifiableList(allocations);
    }

    /**
     * Formats this amount for human-readable console output, e.g. {@code ₹250.50}.
     */
    public String format() {
        String symbol = INR.equals(currency) ? "₹" : currency.getCurrencyCode() + " ";
        long absPaise = Math.abs(amountInPaise);
        long whole = absPaise / 100L;
        long frac = absPaise % 100L;
        String sign = amountInPaise < 0 ? "-" : "";
        return String.format("%s%s%d.%02d", sign, symbol, whole, frac);
    }

    private void assertSameCurrency(Money other) {
        if (other == null) {
            throw new InvalidMoneyOperationException("Operand Money must not be null");
        }
        if (!this.currency.equals(other.currency)) {
            throw new InvalidMoneyOperationException(
                    "Currency mismatch: cannot combine " + this.currency.getCurrencyCode()
                            + " with " + other.currency.getCurrencyCode());
        }
    }

    @Override
    public int compareTo(Money other) {
        assertSameCurrency(other);
        return Long.compare(this.amountInPaise, other.amountInPaise);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Money money)) {
            return false;
        }
        return amountInPaise == money.amountInPaise && currency.equals(money.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(amountInPaise, currency);
    }

    @Override
    public String toString() {
        return format();
    }
}
