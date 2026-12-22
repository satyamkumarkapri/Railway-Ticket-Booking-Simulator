package com.railway.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDateTime;

@Entity
@Table(name = "trains")
public class TrainEntity {

    @Id
    @Column(name = "train_id", length = 64, nullable = false)
    private String trainId;

    @Column(name = "train_number", length = 6, nullable = false, unique = true)
    private String trainNumber;

    @Column(name = "train_name", length = 120, nullable = false)
    private String trainName;

    @Column(name = "source_station_code", length = 5, nullable = false)
    private String sourceStationCode;

    @Column(name = "destination_station_code", length = 5, nullable = false)
    private String destinationStationCode;

    @Column(name = "departure_time", nullable = false)
    private LocalDateTime departureTime;

    @Column(name = "arrival_time", nullable = false)
    private LocalDateTime arrivalTime;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected TrainEntity() {
    }

    public TrainEntity(String trainId,
                       String trainNumber,
                       String trainName,
                       String sourceStationCode,
                       String destinationStationCode,
                       LocalDateTime departureTime,
                       LocalDateTime arrivalTime) {
        this.trainId = trainId;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.sourceStationCode = sourceStationCode;
        this.destinationStationCode = destinationStationCode;
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
    }

    public void updateSchedule(String trainNumber,
                               String trainName,
                               String sourceStationCode,
                               String destinationStationCode,
                               LocalDateTime departureTime,
                               LocalDateTime arrivalTime) {
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.sourceStationCode = sourceStationCode;
        this.destinationStationCode = destinationStationCode;
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
    }

    public String getTrainId() { return trainId; }
    public String getTrainNumber() { return trainNumber; }
    public String getTrainName() { return trainName; }
    public String getSourceStationCode() { return sourceStationCode; }
    public String getDestinationStationCode() { return destinationStationCode; }
    public LocalDateTime getDepartureTime() { return departureTime; }
    public LocalDateTime getArrivalTime() { return arrivalTime; }
    public long getVersion() { return version; }
}
