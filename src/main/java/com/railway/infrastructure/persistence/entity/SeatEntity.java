package com.railway.infrastructure.persistence.entity;

import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.SeatType;
import com.railway.domain.enums.TravelClass;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "seats")
public class SeatEntity {

    @Id
    @Column(name = "seat_pk", length = 128, nullable = false)
    private String seatPk;

    @Column(name = "train_id", length = 64, nullable = false)
    private String trainId;

    @Column(name = "coach_id", length = 80, nullable = false)
    private String coachId;

    @Column(name = "seat_code", length = 32, nullable = false)
    private String seatCode;

    @Column(name = "coach_number", length = 16, nullable = false)
    private String coachNumber;

    @Column(name = "seat_number", nullable = false)
    private int seatNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "travel_class", length = 24, nullable = false)
    private TravelClass travelClass;

    @Enumerated(EnumType.STRING)
    @Column(name = "seat_type", length = 24, nullable = false)
    private SeatType seatType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private SeatStatus status;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected SeatEntity() {
    }

    public SeatEntity(String seatPk,
                      String trainId,
                      String coachId,
                      String seatCode,
                      String coachNumber,
                      int seatNumber,
                      TravelClass travelClass,
                      SeatType seatType,
                      SeatStatus status) {
        this.seatPk = seatPk;
        this.trainId = trainId;
        this.coachId = coachId;
        this.seatCode = seatCode;
        this.coachNumber = coachNumber;
        this.seatNumber = seatNumber;
        this.travelClass = travelClass;
        this.seatType = seatType;
        this.status = status;
    }

    public static String buildPk(String trainId, String seatCode) {
        return trainId + ":" + seatCode;
    }

    public void setStatus(SeatStatus status) {
        this.status = status;
    }

    public String getSeatPk() { return seatPk; }
    public String getTrainId() { return trainId; }
    public String getCoachId() { return coachId; }
    public String getSeatCode() { return seatCode; }
    public String getCoachNumber() { return coachNumber; }
    public int getSeatNumber() { return seatNumber; }
    public TravelClass getTravelClass() { return travelClass; }
    public SeatType getSeatType() { return seatType; }
    public SeatStatus getStatus() { return status; }
    public long getVersion() { return version; }
}
