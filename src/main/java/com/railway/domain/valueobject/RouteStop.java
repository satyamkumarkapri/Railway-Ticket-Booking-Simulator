package com.railway.domain.valueobject;

import com.railway.validation.Contract;

import java.time.LocalTime;

/**
 * Immutable Value Object representing a single stop along a train's {@link Route}.
 * <p>
 * Invariants:
 * <ul>
 *     <li>{@code station} is non-null.</li>
 *     <li>{@code distanceFromSourceKm} is non-negative.</li>
 *     <li>At least one of {@code arrivalTime} or {@code departureTime} is non-null.</li>
 * </ul>
 */
public record RouteStop(Station station, LocalTime arrivalTime, LocalTime departureTime, int distanceFromSourceKm) {

    public RouteStop {
        Contract.requireNonNull(station, "station");
        Contract.require(distanceFromSourceKm >= 0, "distanceFromSourceKm cannot be negative");
        Contract.require(arrivalTime != null || departureTime != null,
                "At least one of arrivalTime or departureTime must be provided for stop " + station.code());
    }
}
