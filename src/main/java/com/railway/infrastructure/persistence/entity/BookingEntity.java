package com.railway.infrastructure.persistence.entity;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.TravelClass;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "bookings")
public class BookingEntity {

    @Id
    @Column(name = "booking_id", length = 64, nullable = false)
    private String bookingId;

    @Column(name = "pnr", length = 10, nullable = false, unique = true)
    private String pnr;

    @Column(name = "passenger_id", length = 64, nullable = false)
    private String passengerId;

    @Column(name = "train_id", length = 64, nullable = false)
    private String trainId;

    @Enumerated(EnumType.STRING)
    @Column(name = "travel_class", length = 24, nullable = false)
    private TravelClass travelClass;

    @Column(name = "journey_date", nullable = false)
    private LocalDate journeyDate;

    @Column(name = "booking_date", nullable = false)
    private LocalDateTime bookingDate;

    @Column(name = "total_fare_paise", nullable = false)
    private long totalFarePaise;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private BookingStatus status;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected BookingEntity() {
    }

    public BookingEntity(String bookingId,
                         String pnr,
                         String passengerId,
                         String trainId,
                         TravelClass travelClass,
                         LocalDate journeyDate,
                         LocalDateTime bookingDate,
                         long totalFarePaise,
                         String currency,
                         BookingStatus status,
                         LocalDateTime cancelledAt,
                         String failureReason) {
        this.bookingId = bookingId;
        this.pnr = pnr;
        this.passengerId = passengerId;
        this.trainId = trainId;
        this.travelClass = travelClass;
        this.journeyDate = journeyDate;
        this.bookingDate = bookingDate;
        this.totalFarePaise = totalFarePaise;
        this.currency = currency;
        this.status = status;
        this.cancelledAt = cancelledAt;
        this.failureReason = failureReason;
    }

    public void updateState(long totalFarePaise,
                            BookingStatus status,
                            LocalDateTime cancelledAt,
                            String failureReason) {
        this.totalFarePaise = totalFarePaise;
        this.status = status;
        this.cancelledAt = cancelledAt;
        this.failureReason = failureReason;
    }

    public String getBookingId() { return bookingId; }
    public String getPnr() { return pnr; }
    public String getPassengerId() { return passengerId; }
    public String getTrainId() { return trainId; }
    public TravelClass getTravelClass() { return travelClass; }
    public LocalDate getJourneyDate() { return journeyDate; }
    public LocalDateTime getBookingDate() { return bookingDate; }
    public long getTotalFarePaise() { return totalFarePaise; }
    public String getCurrency() { return currency; }
    public BookingStatus getStatus() { return status; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public String getFailureReason() { return failureReason; }
    public long getVersion() { return version; }
}
