package com.railway.infrastructure.persistence.entity;

import com.railway.domain.enums.TravelClass;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "tickets")
public class TicketEntity {

    @Id
    @Column(name = "ticket_id", length = 64, nullable = false)
    private String ticketId;

    @Column(name = "booking_id", length = 64, nullable = false, unique = true)
    private String bookingId;

    @Column(name = "pnr", length = 10, nullable = false, unique = true)
    private String pnr;

    @Column(name = "passenger_name", length = 80, nullable = false)
    private String passengerName;

    @Column(name = "train_number", length = 6, nullable = false)
    private String trainNumber;

    @Column(name = "train_name", length = 120, nullable = false)
    private String trainName;

    @Column(name = "source_code", length = 5, nullable = false)
    private String sourceCode;

    @Column(name = "destination_code", length = 5, nullable = false)
    private String destinationCode;

    @Column(name = "departure_time", nullable = false)
    private LocalDateTime departureTime;

    @Column(name = "arrival_time", nullable = false)
    private LocalDateTime arrivalTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "travel_class", length = 24, nullable = false)
    private TravelClass travelClass;

    @Column(name = "seat_codes", length = 500, nullable = false)
    private String seatCodes;

    @Column(name = "total_fare_paise", nullable = false)
    private long totalFarePaise;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt;

    protected TicketEntity() {
    }

    public TicketEntity(String ticketId,
                        String bookingId,
                        String pnr,
                        String passengerName,
                        String trainNumber,
                        String trainName,
                        String sourceCode,
                        String destinationCode,
                        LocalDateTime departureTime,
                        LocalDateTime arrivalTime,
                        TravelClass travelClass,
                        String seatCodes,
                        long totalFarePaise,
                        String currency,
                        LocalDateTime issuedAt) {
        this.ticketId = ticketId;
        this.bookingId = bookingId;
        this.pnr = pnr;
        this.passengerName = passengerName;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.sourceCode = sourceCode;
        this.destinationCode = destinationCode;
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        this.travelClass = travelClass;
        this.seatCodes = seatCodes;
        this.totalFarePaise = totalFarePaise;
        this.currency = currency;
        this.issuedAt = issuedAt;
    }

    public String getTicketId() { return ticketId; }
    public String getBookingId() { return bookingId; }
    public String getPnr() { return pnr; }
    public String getPassengerName() { return passengerName; }
    public String getTrainNumber() { return trainNumber; }
    public String getTrainName() { return trainName; }
    public String getSourceCode() { return sourceCode; }
    public String getDestinationCode() { return destinationCode; }
    public LocalDateTime getDepartureTime() { return departureTime; }
    public LocalDateTime getArrivalTime() { return arrivalTime; }
    public TravelClass getTravelClass() { return travelClass; }
    public String getSeatCodes() { return seatCodes; }
    public long getTotalFarePaise() { return totalFarePaise; }
    public String getCurrency() { return currency; }
    public LocalDateTime getIssuedAt() { return issuedAt; }
}
