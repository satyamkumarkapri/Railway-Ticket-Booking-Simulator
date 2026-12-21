package com.railway.domain.model;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.identifier.TrainId;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.Route;
import com.railway.domain.valueobject.Station;
import com.railway.validation.Contract;
import com.railway.validation.Validators;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Aggregate Root representing a Train with its schedule, route, base fares, and seat inventory.
 * <p>
 * <b>Object Invariants:</b>
 * <ul>
 *     <li>{@code trainId} is never null.</li>
 *     <li>{@code trainNumber} is a valid 4-6 digit numeric string (uniqueness enforced by {@code TrainRepository}).</li>
 *     <li>{@code trainName} is non-blank.</li>
 *     <li>{@code source} and {@code destination} are non-null and cannot be identical.</li>
 *     <li>{@code route} is valid and matches {@code source} and {@code destination}.</li>
 *     <li>{@code departureTime} strictly precedes {@code arrivalTime}.</li>
 *     <li>{@code seatInventory} contains no duplicate {@link SeatId}s and is non-empty.</li>
 *     <li>All configured base fares are non-negative.</li>
 * </ul>
 * Entity equality is based strictly on {@link TrainId}.
 */
public class Train {

    private final TrainId trainId;
    private final String trainNumber;
    private final String trainName;
    private final Station source;
    private final Station destination;
    private final Route route;
    private final LocalDateTime departureTime;
    private final LocalDateTime arrivalTime;
    private final Map<SeatId, Seat> seatInventory;
    private final Map<TravelClass, Money> baseFares;

    public Train(TrainId trainId,
                 String trainNumber,
                 String trainName,
                 Station source,
                 Station destination,
                 Route route,
                 LocalDateTime departureTime,
                 LocalDateTime arrivalTime,
                 List<Seat> seats,
                 Map<TravelClass, Money> baseFares) {
        this.trainId = Contract.requireNonNull(trainId, "trainId");
        this.trainNumber = Contract.requireNonBlank(trainNumber, "trainNumber");
        Contract.require(Validators.isValidTrainNumber(this.trainNumber),
                "Train number must be 4 to 6 digits, got: " + this.trainNumber);
        this.trainName = Contract.requireNonBlank(trainName, "trainName");
        this.source = Contract.requireNonNull(source, "source");
        this.destination = Contract.requireNonNull(destination, "destination");
        Contract.require(!source.code().equals(destination.code()),
                "Source and destination stations cannot be identical: " + source.code());

        this.route = Contract.requireNonNull(route, "route");
        Contract.require(route.getSource().code().equals(source.code()),
                "Route source (" + route.getSource().code() + ") must match train source (" + source.code() + ")");
        Contract.require(route.getDestination().code().equals(destination.code()),
                "Route destination (" + route.getDestination().code() + ") must match train destination (" + destination.code() + ")");

        this.departureTime = Contract.requireNonNull(departureTime, "departureTime");
        this.arrivalTime = Contract.requireNonNull(arrivalTime, "arrivalTime");
        Contract.require(departureTime.isBefore(arrivalTime),
                "Departure time must precede arrival time");

        Contract.requireNonNull(seats, "seats");
        Contract.require(!seats.isEmpty(), "Train seat inventory cannot be empty");

        Map<SeatId, Seat> inventory = new LinkedHashMap<>();
        for (Seat seat : seats) {
            Contract.requireNonNull(seat, "seat element");
            Seat previous = inventory.putIfAbsent(seat.getSeatId(), seat);
            Contract.require(previous == null,
                    "Duplicate seat ID detected in train " + this.trainNumber + ": " + seat.getSeatId());
        }
        this.seatInventory = inventory;

        Contract.requireNonNull(baseFares, "baseFares");
        EnumMap<TravelClass, Money> faresCopy = new EnumMap<>(TravelClass.class);
        for (Map.Entry<TravelClass, Money> entry : baseFares.entrySet()) {
            TravelClass travelClass = Contract.requireNonNull(entry.getKey(), "fare travelClass");
            Money fare = Contract.requireNonNull(entry.getValue(), "fare amount");
            fare.requireNonNegative("Base fare for " + travelClass);
            faresCopy.put(travelClass, fare);
        }
        this.baseFares = faresCopy;

        checkInvariants();
    }

    private void checkInvariants() {
        Contract.checkInvariant(trainId != null, "trainId must not be null");
        Contract.checkInvariant(!source.code().equals(destination.code()), "source and destination must differ");
        Contract.checkInvariant(departureTime.isBefore(arrivalTime), "departure must precede arrival");
        Contract.checkInvariant(!seatInventory.isEmpty(), "seatInventory must not be empty");
    }

    public TrainId getTrainId() {
        return trainId;
    }

    public String getTrainNumber() {
        return trainNumber;
    }

    public String getTrainName() {
        return trainName;
    }

    public Station getSource() {
        return source;
    }

    public Station getDestination() {
        return destination;
    }

    public Route getRoute() {
        return route;
    }

    public LocalDateTime getDepartureTime() {
        return departureTime;
    }

    public LocalDateTime getArrivalTime() {
        return arrivalTime;
    }

    /**
     * Returns an unmodifiable defensive snapshot of all seats in this train.
     */
    public List<Seat> getSeats() {
        return Collections.unmodifiableList(new ArrayList<>(seatInventory.values()));
    }

    public Optional<Seat> findSeat(SeatId seatId) {
        if (seatId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(seatInventory.get(seatId));
    }

    public List<Seat> getSeatsByClass(TravelClass travelClass) {
        Contract.requireNonNull(travelClass, "travelClass");
        return seatInventory.values().stream()
                .filter(seat -> seat.getTravelClass() == travelClass)
                .toList();
    }

    public List<Seat> getAvailableSeatsByClass(TravelClass travelClass) {
        Contract.requireNonNull(travelClass, "travelClass");
        return seatInventory.values().stream()
                .filter(seat -> seat.getTravelClass() == travelClass && seat.isAvailable())
                .toList();
    }

    public long countAvailableSeats(TravelClass travelClass) {
        Contract.requireNonNull(travelClass, "travelClass");
        return seatInventory.values().stream()
                .filter(seat -> seat.getTravelClass() == travelClass && seat.isAvailable())
                .count();
    }

    public long countTotalAvailableSeats() {
        return seatInventory.values().stream()
                .filter(Seat::isAvailable)
                .count();
    }

    public int getTotalSeatCount() {
        return seatInventory.size();
    }

    public Set<TravelClass> getAvailableClasses() {
        return seatInventory.values().stream()
                .map(Seat::getTravelClass)
                .collect(Collectors.toUnmodifiableSet());
    }

    public Map<TravelClass, Money> getBaseFares() {
        return Collections.unmodifiableMap(new EnumMap<>(baseFares));
    }

    public Optional<Money> getBaseFare(TravelClass travelClass) {
        return Optional.ofNullable(baseFares.get(travelClass));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Train train)) {
            return false;
        }
        return trainId.equals(train.trainId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(trainId);
    }

    @Override
    public String toString() {
        return trainNumber + " - " + trainName + " (" + source.code() + " -> " + destination.code() + ")";
    }
}
