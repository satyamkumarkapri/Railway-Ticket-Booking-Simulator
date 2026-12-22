package com.railway.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalTime;

@Entity
@Table(name = "train_routes")
public class TrainRouteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "route_stop_id")
    private Long routeStopId;

    @Column(name = "train_id", length = 64, nullable = false)
    private String trainId;

    @Column(name = "station_code", length = 5, nullable = false)
    private String stationCode;

    @Column(name = "stop_order", nullable = false)
    private int stopOrder;

    @Column(name = "arrival_time")
    private LocalTime arrivalTime;

    @Column(name = "departure_time")
    private LocalTime departureTime;

    @Column(name = "distance_from_source_km", nullable = false)
    private int distanceFromSourceKm;

    protected TrainRouteEntity() {
    }

    public TrainRouteEntity(String trainId,
                            String stationCode,
                            int stopOrder,
                            LocalTime arrivalTime,
                            LocalTime departureTime,
                            int distanceFromSourceKm) {
        this.trainId = trainId;
        this.stationCode = stationCode;
        this.stopOrder = stopOrder;
        this.arrivalTime = arrivalTime;
        this.departureTime = departureTime;
        this.distanceFromSourceKm = distanceFromSourceKm;
    }

    public Long getRouteStopId() { return routeStopId; }
    public String getTrainId() { return trainId; }
    public String getStationCode() { return stationCode; }
    public int getStopOrder() { return stopOrder; }
    public LocalTime getArrivalTime() { return arrivalTime; }
    public LocalTime getDepartureTime() { return departureTime; }
    public int getDistanceFromSourceKm() { return distanceFromSourceKm; }
}
