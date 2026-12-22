package com.railway.infrastructure.persistence.entity;

import com.railway.domain.enums.TravelClass;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;

@Entity
@Table(name = "train_base_fares")
public class TrainBaseFareEntity {

    @EmbeddedId
    private TrainBaseFareId id;

    @Column(name = "fare_paise", nullable = false)
    private long farePaise;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    protected TrainBaseFareEntity() {
    }

    public TrainBaseFareEntity(String trainId, TravelClass travelClass, long farePaise, String currency) {
        this.id = new TrainBaseFareId(trainId, travelClass);
        this.farePaise = farePaise;
        this.currency = currency;
    }

    public TrainBaseFareId getId() { return id; }
    public long getFarePaise() { return farePaise; }
    public String getCurrency() { return currency; }

    @Embeddable
    public static class TrainBaseFareId implements Serializable {
        private static final long serialVersionUID = 1L;

        @Column(name = "train_id", length = 64, nullable = false)
        private String trainId;

        @Enumerated(EnumType.STRING)
        @Column(name = "travel_class", length = 24, nullable = false)
        private TravelClass travelClass;

        protected TrainBaseFareId() {
        }

        public TrainBaseFareId(String trainId, TravelClass travelClass) {
            this.trainId = trainId;
            this.travelClass = travelClass;
        }

        public String getTrainId() { return trainId; }
        public TravelClass getTravelClass() { return travelClass; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof TrainBaseFareId that)) return false;
            return Objects.equals(trainId, that.trainId) && travelClass == that.travelClass;
        }

        @Override
        public int hashCode() {
            return Objects.hash(trainId, travelClass);
        }
    }
}
