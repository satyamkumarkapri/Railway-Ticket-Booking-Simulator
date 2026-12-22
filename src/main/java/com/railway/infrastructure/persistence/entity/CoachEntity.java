package com.railway.infrastructure.persistence.entity;

import com.railway.domain.enums.TravelClass;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "coaches")
public class CoachEntity {

    @Id
    @Column(name = "coach_id", length = 80, nullable = false)
    private String coachId;

    @Column(name = "train_id", length = 64, nullable = false)
    private String trainId;

    @Column(name = "coach_number", length = 16, nullable = false)
    private String coachNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "travel_class", length = 24, nullable = false)
    private TravelClass travelClass;

    @Column(name = "total_seats", nullable = false)
    private int totalSeats;

    protected CoachEntity() {
    }

    public CoachEntity(String coachId, String trainId, String coachNumber, TravelClass travelClass, int totalSeats) {
        this.coachId = coachId;
        this.trainId = trainId;
        this.coachNumber = coachNumber;
        this.travelClass = travelClass;
        this.totalSeats = totalSeats;
    }

    public String getCoachId() { return coachId; }
    public String getTrainId() { return trainId; }
    public String getCoachNumber() { return coachNumber; }
    public TravelClass getTravelClass() { return travelClass; }
    public int getTotalSeats() { return totalSeats; }
}
