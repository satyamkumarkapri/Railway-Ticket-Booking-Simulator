package com.railway.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "booking_seats")
public class BookingSeatEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "booking_seat_id")
    private Long bookingSeatId;

    @Column(name = "booking_id", length = 64, nullable = false)
    private String bookingId;

    @Column(name = "train_id", length = 64, nullable = false)
    private String trainId;

    @Column(name = "seat_pk", length = 128, nullable = false)
    private String seatPk;

    @Column(name = "seat_code", length = 32, nullable = false)
    private String seatCode;

    @Column(name = "journey_date", nullable = false)
    private LocalDate journeyDate;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "active_allocation_key", length = 200, unique = true)
    private String activeAllocationKey;

    @Column(name = "allocated_at", nullable = false)
    private Instant allocatedAt;

    @Column(name = "released_at")
    private Instant releasedAt;

    protected BookingSeatEntity() {
    }

    public BookingSeatEntity(String bookingId,
                             String trainId,
                             String seatPk,
                             String seatCode,
                             LocalDate journeyDate,
                             Instant allocatedAt) {
        this.bookingId = bookingId;
        this.trainId = trainId;
        this.seatPk = seatPk;
        this.seatCode = seatCode;
        this.journeyDate = journeyDate;
        this.active = true;
        this.activeAllocationKey = buildAllocationKey(trainId, journeyDate, seatPk);
        this.allocatedAt = allocatedAt != null ? allocatedAt : Instant.now();
    }

    public static String buildAllocationKey(String trainId, LocalDate journeyDate, String seatPk) {
        return trainId + "|" + journeyDate + "|" + seatPk;
    }

    public void release(Instant releasedAt) {
        this.active = false;
        this.activeAllocationKey = null;
        this.releasedAt = releasedAt != null ? releasedAt : Instant.now();
    }

    public void reactivate() {
        this.active = true;
        this.activeAllocationKey = buildAllocationKey(trainId, journeyDate, seatPk);
        this.releasedAt = null;
    }

    public Long getBookingSeatId() { return bookingSeatId; }
    public String getBookingId() { return bookingId; }
    public String getTrainId() { return trainId; }
    public String getSeatPk() { return seatPk; }
    public String getSeatCode() { return seatCode; }
    public LocalDate getJourneyDate() { return journeyDate; }
    public boolean isActive() { return active; }
    public String getActiveAllocationKey() { return activeAllocationKey; }
    public Instant getAllocatedAt() { return allocatedAt; }
    public Instant getReleasedAt() { return releasedAt; }
}
