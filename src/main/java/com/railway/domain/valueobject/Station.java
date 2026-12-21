package com.railway.domain.valueobject;

import com.railway.validation.Contract;
import com.railway.validation.Validators;

/**
 * Immutable Value Object representing a railway station.
 * <p>
 * Invariants:
 * <ul>
 *     <li>{@code code} is 2-5 uppercase letters (e.g., NDLS, CSMT, HWH).</li>
 *     <li>{@code name} and {@code city} are non-blank.</li>
 * </ul>
 */
public record Station(String code, String name, String city) {

    public Station {
        code = Contract.requireNonBlank(code, "station code").toUpperCase();
        Contract.require(Validators.isValidStationCode(code),
                "Station code must be 2 to 5 uppercase letters, got: " + code);
        name = Contract.requireNonBlank(name, "station name");
        city = Contract.requireNonBlank(city, "station city");
    }

    @Override
    public String toString() {
        return name + " (" + code + ")";
    }
}
