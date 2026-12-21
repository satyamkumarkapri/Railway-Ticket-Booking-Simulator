package com.railway.domain.model;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.identifier.TicketId;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.domain.valueobject.Station;
import com.railway.validation.Contract;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable snapshot issued for a confirmed {@link Booking}.
 * <p>
 * <b>Object Invariants:</b>
 * <ul>
 *     <li>{@code ticketId} and {@code pnr} are non-null.</li>
 *     <li>{@code seatIds} contains at least one seat and is unmodifiable.</li>
 *     <li>{@code totalFare} is non-negative.</li>
 * </ul>
 */
public final class Ticket {

    private final TicketId ticketId;
    private final PNR pnr;
    private final String passengerName;
    private final String trainNumber;
    private final String trainName;
    private final Station source;
    private final Station destination;
    private final LocalDateTime departureTime;
    private final LocalDateTime arrivalTime;
    private final TravelClass travelClass;
    private final List<SeatId> seatIds;
    private final Money totalFare;
    private final LocalDateTime issuedAt;

    public Ticket(TicketId ticketId,
                  PNR pnr,
                  String passengerName,
                  String trainNumber,
                  String trainName,
                  Station source,
                  Station destination,
                  LocalDateTime departureTime,
                  LocalDateTime arrivalTime,
                  TravelClass travelClass,
                  List<SeatId> seatIds,
                  Money totalFare,
                  LocalDateTime issuedAt) {
        this.ticketId = Contract.requireNonNull(ticketId, "ticketId");
        this.pnr = Contract.requireNonNull(pnr, "pnr");
        this.passengerName = Contract.requireNonBlank(passengerName, "passengerName");
        this.trainNumber = Contract.requireNonBlank(trainNumber, "trainNumber");
        this.trainName = Contract.requireNonBlank(trainName, "trainName");
        this.source = Contract.requireNonNull(source, "source");
        this.destination = Contract.requireNonNull(destination, "destination");
        this.departureTime = Contract.requireNonNull(departureTime, "departureTime");
        this.arrivalTime = Contract.requireNonNull(arrivalTime, "arrivalTime");
        this.travelClass = Contract.requireNonNull(travelClass, "travelClass");
        Contract.requireNonNull(seatIds, "seatIds");
        Contract.require(!seatIds.isEmpty(), "Ticket must contain at least one seat");
        this.seatIds = Collections.unmodifiableList(new ArrayList<>(seatIds));
        this.totalFare = Contract.requireNonNull(totalFare, "totalFare").requireNonNegative("Ticket fare");
        this.issuedAt = Contract.requireNonNull(issuedAt, "issuedAt");
    }

    public static Ticket fromConfirmedBooking(Booking booking) {
        Contract.requireNonNull(booking, "booking");
        List<SeatId> seatIds = booking.getSelectedSeats().stream()
                .map(Seat::getSeatId)
                .toList();
        return new Ticket(
                TicketId.generate(),
                booking.getPnr(),
                booking.getPassenger().getFullName(),
                booking.getTrain().getTrainNumber(),
                booking.getTrain().getTrainName(),
                booking.getTrain().getSource(),
                booking.getTrain().getDestination(),
                booking.getTrain().getDepartureTime(),
                booking.getTrain().getArrivalTime(),
                booking.getTravelClass(),
                seatIds,
                booking.getTotalFare(),
                LocalDateTime.now()
        );
    }

    public TicketId getTicketId() {
        return ticketId;
    }

    public PNR getPnr() {
        return pnr;
    }

    public String getPassengerName() {
        return passengerName;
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

    public LocalDateTime getDepartureTime() {
        return departureTime;
    }

    public LocalDateTime getArrivalTime() {
        return arrivalTime;
    }

    public TravelClass getTravelClass() {
        return travelClass;
    }

    public List<SeatId> getSeatIds() {
        return seatIds;
    }

    public Money getTotalFare() {
        return totalFare;
    }

    public LocalDateTime getIssuedAt() {
        return issuedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Ticket ticket)) {
            return false;
        }
        return ticketId.equals(ticket.ticketId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ticketId);
    }
}
