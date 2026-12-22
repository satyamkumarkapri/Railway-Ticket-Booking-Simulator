package com.railway.infrastructure.persistence.repository;

import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.RouteStop;
import com.railway.domain.valueobject.Station;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.entity.StationEntity;
import com.railway.infrastructure.persistence.entity.TrainBaseFareEntity;
import com.railway.infrastructure.persistence.entity.TrainEntity;
import com.railway.infrastructure.persistence.entity.TrainRouteEntity;
import com.railway.infrastructure.persistence.jpa.CoachJpaRepository;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.infrastructure.persistence.jpa.StationJpaRepository;
import com.railway.infrastructure.persistence.jpa.TrainBaseFareJpaRepository;
import com.railway.infrastructure.persistence.jpa.TrainJpaRepository;
import com.railway.infrastructure.persistence.jpa.TrainRouteJpaRepository;
import com.railway.infrastructure.persistence.mapper.TrainMapper;
import com.railway.repository.TrainRepository;
import com.railway.validation.Contract;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class JpaTrainRepositoryAdapter implements TrainRepository {

    private final TrainJpaRepository trainJpa;
    private final StationJpaRepository stationJpa;
    private final TrainRouteJpaRepository routeJpa;
    private final CoachJpaRepository coachJpa;
    private final SeatJpaRepository seatJpa;
    private final TrainBaseFareJpaRepository baseFareJpa;
    private final TrainMapper mapper;

    public JpaTrainRepositoryAdapter(TrainJpaRepository trainJpa,
                                     StationJpaRepository stationJpa,
                                     TrainRouteJpaRepository routeJpa,
                                     CoachJpaRepository coachJpa,
                                     SeatJpaRepository seatJpa,
                                     TrainBaseFareJpaRepository baseFareJpa,
                                     TrainMapper mapper) {
        this.trainJpa = trainJpa;
        this.stationJpa = stationJpa;
        this.routeJpa = routeJpa;
        this.coachJpa = coachJpa;
        this.seatJpa = seatJpa;
        this.baseFareJpa = baseFareJpa;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public Train save(Train train) {
        Contract.requireNonNull(train, "train");
        Optional<TrainEntity> byNumber = trainJpa.findByTrainNumber(train.getTrainNumber());
        Contract.require(byNumber.isEmpty() || byNumber.get().getTrainId().equals(train.getTrainId().value()),
                "Duplicate train number: " + train.getTrainNumber());

        ensureStationExists(train.getSource());
        ensureStationExists(train.getDestination());
        for (RouteStop stop : train.getRoute().getStops()) {
            ensureStationExists(stop.station());
        }

        String trainId = train.getTrainId().value();
        boolean exists = trainJpa.existsById(trainId);
        TrainEntity entity = trainJpa.findById(trainId)
                .map(existing -> {
                    existing.updateSchedule(
                            train.getTrainNumber(),
                            train.getTrainName(),
                            train.getSource().code(),
                            train.getDestination().code(),
                            train.getDepartureTime(),
                            train.getArrivalTime()
                    );
                    return existing;
                })
                .orElseGet(() -> new TrainEntity(
                        trainId,
                        train.getTrainNumber(),
                        train.getTrainName(),
                        train.getSource().code(),
                        train.getDestination().code(),
                        train.getDepartureTime(),
                        train.getArrivalTime()
                ));
        trainJpa.saveAndFlush(entity);

        if (!exists) {
            routeJpa.saveAll(mapper.toRouteEntities(train));
            baseFareJpa.saveAll(mapper.toBaseFareEntities(train));
            coachJpa.saveAll(mapper.toCoachEntities(train));
            seatJpa.saveAll(mapper.toSeatEntities(train));
        } else {
            // Update seat statuses for existing seats
            Map<String, SeatEntity> existingSeats = seatJpa.findByTrainIdOrderByCoachNumberAscSeatNumberAsc(trainId)
                    .stream().collect(Collectors.toMap(SeatEntity::getSeatPk, Function.identity()));
            for (SeatEntity target : mapper.toSeatEntities(train)) {
                SeatEntity current = existingSeats.get(target.getSeatPk());
                if (current != null) {
                    current.setStatus(target.getStatus());
                    seatJpa.save(current);
                } else {
                    seatJpa.save(target);
                }
            }
        }
        return loadDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Train> findById(TrainId id) {
        Contract.requireNonNull(id, "trainId");
        return trainJpa.findById(id.value()).map(this::loadDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Train> findByTrainNumber(String trainNumber) {
        String normalized = Contract.requireNonBlank(trainNumber, "trainNumber");
        return trainJpa.findByTrainNumber(normalized).map(this::loadDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByTrainNumber(String trainNumber) {
        if (trainNumber == null || trainNumber.isBlank()) {
            return false;
        }
        return trainJpa.existsByTrainNumber(trainNumber.trim());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Train> findByRoute(String sourceQuery, String destinationQuery) {
        String src = Contract.requireNonBlank(sourceQuery, "sourceQuery");
        String dest = Contract.requireNonBlank(destinationQuery, "destinationQuery");
        return findAll().stream()
                .filter(t -> t.getRoute().connects(src, dest))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Train> search(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return findAll();
        }
        String query = keyword.trim().toLowerCase();
        return findAll().stream()
                .filter(train -> train.getTrainNumber().toLowerCase().contains(query)
                        || train.getTrainName().toLowerCase().contains(query)
                        || train.getSource().code().toLowerCase().contains(query)
                        || train.getSource().city().toLowerCase().contains(query)
                        || train.getDestination().code().toLowerCase().contains(query)
                        || train.getDestination().city().toLowerCase().contains(query)
                        || train.getRoute().containsStation(query))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Train> findAll() {
        Map<String, StationEntity> stations = stationJpa.findAll().stream()
                .collect(Collectors.toMap(StationEntity::getStationCode, Function.identity()));
        return trainJpa.findAll().stream()
                .map(t -> loadDomain(t, stations))
                .toList();
    }

    @Override
    @Transactional
    public boolean deleteById(TrainId id) {
        Contract.requireNonNull(id, "trainId");
        if (!trainJpa.existsById(id.value())) {
            return false;
        }
        trainJpa.deleteById(id.value());
        return true;
    }

    private Train loadDomain(TrainEntity entity) {
        Map<String, StationEntity> stations = stationJpa.findAll().stream()
                .collect(Collectors.toMap(StationEntity::getStationCode, Function.identity()));
        return loadDomain(entity, stations);
    }

    private Train loadDomain(TrainEntity entity, Map<String, StationEntity> stations) {
        String trainId = entity.getTrainId();
        List<TrainRouteEntity> routes = routeJpa.findByTrainIdOrderByStopOrderAsc(trainId);
        List<SeatEntity> seats = seatJpa.findByTrainIdOrderByCoachNumberAscSeatNumberAsc(trainId);
        List<TrainBaseFareEntity> fares = baseFareJpa.findByIdTrainId(trainId);
        return mapper.toDomain(entity, stations, routes, seats, fares);
    }

    private void ensureStationExists(Station station) {
        if (!stationJpa.existsById(station.code())) {
            stationJpa.save(new StationEntity(station.code(), station.name(), station.city(), Instant.now()));
        }
    }
}
