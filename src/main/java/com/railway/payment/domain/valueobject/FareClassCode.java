package com.railway.payment.domain.valueobject;

import com.railway.domain.enums.TravelClass;
import com.railway.validation.Contract;

import java.util.Locale;

/**
 * Extensible travel class key used by the pricing strategy registry.
 * <p>
 * Reuses Part 1's {@link TravelClass} enum directly for existing classes while allowing
 * additional classes (such as {@link #GENERAL} or future classes like Executive Chair Car {@code EC})
 * to be priced without modifying Part 1's enum or booking logic (Open/Closed Principle).
 */
public record FareClassCode(String code, String displayName) {

    public static final FareClassCode GENERAL = new FareClassCode("GN", "General");
    public static final FareClassCode SLEEPER = fromTravelClass(TravelClass.SLEEPER);
    public static final FareClassCode THIRD_AC = fromTravelClass(TravelClass.THIRD_AC);
    public static final FareClassCode SECOND_AC = fromTravelClass(TravelClass.SECOND_AC);
    public static final FareClassCode FIRST_AC = fromTravelClass(TravelClass.FIRST_AC);
    public static final FareClassCode CHAIR_CAR = fromTravelClass(TravelClass.CHAIR_CAR);

    public FareClassCode {
        code = Contract.requireNonBlank(code, "FareClassCode code").toUpperCase(Locale.ROOT);
        displayName = Contract.requireNonBlank(displayName, "FareClassCode displayName");
    }

    public static FareClassCode fromTravelClass(TravelClass travelClass) {
        Contract.requireNonNull(travelClass, "travelClass");
        return new FareClassCode(travelClass.getCode(), travelClass.getDisplayName());
    }

    public static FareClassCode of(String code, String displayName) {
        return new FareClassCode(code, displayName);
    }

    @Override
    public String toString() {
        return displayName + " (" + code + ")";
    }
}
