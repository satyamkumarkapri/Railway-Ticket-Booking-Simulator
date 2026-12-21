package com.railway.domain.valueobject;

import com.railway.validation.Contract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable Value Object representing the ordered sequence of stops on a train route.
 * <p>
 * Class invariants:
 * <ul>
 *     <li>A route contains at least two stops (source and destination).</li>
 *     <li>No duplicate station codes appear in the route.</li>
 *     <li>Distances from the source strictly increase along the route.</li>
 *     <li>Stops list is defensively copied and unmodifiable.</li>
 * </ul>
 */
public final class Route {

    private final List<RouteStop> stops;

    public Route(List<RouteStop> stops) {
        Contract.requireNonNull(stops, "route stops");
        Contract.require(stops.size() >= 2, "Route must contain at least 2 stops (source and destination)");

        List<RouteStop> copy = new ArrayList<>(stops.size());
        Set<String> seenCodes = new HashSet<>();
        int previousDistance = -1;

        for (RouteStop stop : stops) {
            Contract.requireNonNull(stop, "route stop element");
            String code = stop.station().code();
            Contract.require(seenCodes.add(code), "Duplicate station in route: " + code);
            Contract.require(stop.distanceFromSourceKm() > previousDistance,
                    "Route distances must strictly increase; violated at station " + code);
            previousDistance = stop.distanceFromSourceKm();
            copy.add(stop);
        }

        this.stops = Collections.unmodifiableList(copy);
        verifyInvariants();
    }

    private void verifyInvariants() {
        Contract.checkInvariant(stops.size() >= 2, "Route must always have at least 2 stops");
        Contract.checkInvariant(
                !stops.getFirst().station().code().equals(stops.getLast().station().code()),
                "Route source and destination cannot be identical");
    }

    public List<RouteStop> getStops() {
        return stops; // Already unmodifiable immutable snapshot
    }

    public Station getSource() {
        return stops.getFirst().station();
    }

    public Station getDestination() {
        return stops.getLast().station();
    }

    public int getTotalDistanceKm() {
        return stops.getLast().distanceFromSourceKm() - stops.getFirst().distanceFromSourceKm();
    }

    public boolean containsStation(String stationCodeOrName) {
        if (stationCodeOrName == null || stationCodeOrName.isBlank()) {
            return false;
        }
        String query = stationCodeOrName.trim().toLowerCase();
        return stops.stream().anyMatch(stop ->
                stop.station().code().toLowerCase().equals(query)
                        || stop.station().name().toLowerCase().contains(query)
                        || stop.station().city().toLowerCase().contains(query));
    }

    /**
     * Checks whether this route serves {@code fromQuery} before {@code toQuery}.
     */
    public boolean connects(String fromQuery, String toQuery) {
        int fromIdx = indexOfStation(fromQuery);
        int toIdx = indexOfStation(toQuery);
        return fromIdx >= 0 && toIdx > fromIdx;
    }

    private int indexOfStation(String query) {
        if (query == null || query.isBlank()) {
            return -1;
        }
        String normalized = query.trim().toLowerCase();
        for (int i = 0; i < stops.size(); i++) {
            Station s = stops.get(i).station();
            if (s.code().toLowerCase().equals(normalized)
                    || s.name().toLowerCase().contains(normalized)
                    || s.city().toLowerCase().contains(normalized)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Route route)) {
            return false;
        }
        return stops.equals(route.stops);
    }

    @Override
    public int hashCode() {
        return Objects.hash(stops);
    }

    @Override
    public String toString() {
        return stops.stream()
                .map(s -> s.station().code())
                .reduce((a, b) -> a + " -> " + b)
                .orElse("");
    }
}
