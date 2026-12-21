package com.railway.domain;

import com.railway.domain.valueobject.Money;
import com.railway.exception.InvalidMoneyOperationException;
import org.junit.jupiter.api.Test;

import java.util.Currency;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MoneyTest {

    @Test
    void storesExactPaiseWithoutFloatingPointDrift() {
        Money fare = Money.ofRupees(250, 50);
        assertEquals(25050L, fare.getAmountInPaise());
        assertEquals("₹250.50", fare.format());

        // Classic floating-point trap: 0.10 + 0.20 must equal exactly 0.30 (30 paise)
        Money sum = Money.ofPaise(10).plus(Money.ofPaise(20));
        assertEquals(Money.ofPaise(30), sum);
        assertEquals("₹0.30", sum.format());
    }

    @Test
    void arithmeticOperationsAreImmutable() {
        Money original = Money.ofRupees(100, 0);
        Money added = original.plus(Money.ofRupees(50, 25));
        Money subtracted = added.minus(Money.ofRupees(25, 25));
        Money multiplied = original.times(3);

        assertEquals(10000L, original.getAmountInPaise());
        assertEquals(15025L, added.getAmountInPaise());
        assertEquals(12500L, subtracted.getAmountInPaise());
        assertEquals(30000L, multiplied.getAmountInPaise());
    }

    @Test
    void allocateDistributesRemainderWithoutLosingPaise() {
        Money total = Money.ofPaise(100);
        List<Money> shares = total.allocate(3);

        assertEquals(3, shares.size());
        assertEquals(Money.ofPaise(34), shares.get(0));
        assertEquals(Money.ofPaise(33), shares.get(1));
        assertEquals(Money.ofPaise(33), shares.get(2));

        Money recomposed = shares.stream().reduce(Money.ZERO_INR, Money::plus);
        assertEquals(total, recomposed);
    }

    @Test
    void rejectsCurrencyMismatchAndNegativeFares() {
        Money inr = Money.ofRupees(100);
        Money usd = Money.ofMinorUnits(1000, Currency.getInstance("USD"));

        assertThrows(InvalidMoneyOperationException.class, () -> inr.plus(usd));
        assertThrows(InvalidMoneyOperationException.class, () -> inr.minus(usd));
        assertThrows(InvalidMoneyOperationException.class, () -> Money.nonNegativePaise(-1));
        assertThrows(InvalidMoneyOperationException.class, () ->
                Money.ofRupees(10).minusNonNegative(Money.ofRupees(20)));
    }

    @Test
    void equalsAndHashCodeFollowValueObjectSemantics() {
        Money a = Money.ofRupees(250, 50);
        Money b = Money.ofPaise(25050L);
        Money c = Money.ofPaise(25051L);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
    }
}
