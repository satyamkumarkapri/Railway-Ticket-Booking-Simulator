package com.railway.payment.domain.valueobject;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.DiscountType;
import com.railway.validation.Contract;

/**
 * Immutable line item describing a single discount applied to a fare breakdown.
 */
public record DiscountLine(
        String code,
        String description,
        DiscountType type,
        Money amount
) {
    public DiscountLine {
        code = Contract.requireNonBlank(code, "discount code");
        description = Contract.requireNonBlank(description, "discount description");
        Contract.requireNonNull(type, "discount type");
        Contract.requireNonNull(amount, "discount amount").requireNonNegative("Discount amount");
    }
}
