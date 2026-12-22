package com.railway.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "stations")
public class StationEntity {

    @Id
    @Column(name = "station_code", length = 5, nullable = false)
    private String stationCode;

    @Column(name = "station_name", length = 120, nullable = false)
    private String stationName;

    @Column(name = "city", length = 80, nullable = false)
    private String city;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StationEntity() {
    }

    public StationEntity(String stationCode, String stationName, String city, Instant createdAt) {
        this.stationCode = stationCode;
        this.stationName = stationName;
        this.city = city;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
    }

    public String getStationCode() { return stationCode; }
    public String getStationName() { return stationName; }
    public String getCity() { return city; }
    public Instant getCreatedAt() { return createdAt; }
}
