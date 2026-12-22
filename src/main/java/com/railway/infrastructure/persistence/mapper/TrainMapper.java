package com.railway.infrastructure.persistence.mapper;

import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.Route;
import com.railway.domain.valueobject.RouteStop;
import com.railway.domain.valueobject.Station;
import com.railway.infrastructure.persistence.entity.CoachEntity;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.entity.StationEntity;
import com.railway.infrastructure.persistence.entity.TrainBaseFareEntity;
import com.railway.infrastructure.persistence.entity.TrainEntity;
import com.railway.infrastructure.persistence.entity.TrainRouteEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Currency;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class TrainMapper {

    public Train toDomain(TrainEntity entity,
                          Map<String, StationEntity> stationsByCode,
                          List<TrainRouteEntity> routeEntities,
                          List<SeatEntity> seatEntities,
                          List<TrainBaseFareEntity> fareEntities) {
        Station source = toStation(stationsByCode.get(entity.getSourceStationCode()));
        Station destination = toStation(stationsByCode.get(entity.getDestinationStationCode()));

        List<RouteStop> stops = routeEntities.stream()
                .map(r -> new RouteStop(
                        toStation(stationsByCode.get(r.getStationCode())),
                        r.getArrivalTime(),
                        r.getDepartureTime(),
                        r.getDistanceFromSourceKm()))
                .toList();
        Route route = new Route(stops);

        List<Seat> seats = seatEntities.stream()
                .map(this::toSeatDomain)
                .toList();

        Map<TravelClass, Money> baseFares = new EnumMap<>(TravelClass.class);
        for (TrainBaseFareEntity fare : fareEntities) {
            baseFares.put(
                    fare.getId().getTravelClass(),
                    Money.ofMinorUnits(fare.getFarePaise(), Currency.getInstance(fare.getCurrency()))
            );
        }

        return new Train(
                TrainId.of(entity.getTrainId()),
                entity.getTrainNumber(),
                entity.getTrainName(),
                source,
                destination,
                route,
                entity.getDepartureTime(),
                entity.getArrivalTime(),
                seats,
                baseFares
        );
    }

    public Seat toSeatDomain(SeatEntity entity) {
        Seat seat = new Seat(
                SeatId.of(entity.getSeatCode()),
                entity.getCoachNumber(),
                entity.getSeatNumber(),
                entity.getTravelClass(),
                entity.getSeatType()
        );
        if (entity.getStatus() == SeatStatus.RESERVED) {
            seat.reserve();
        } else if (entity.getStatus() == SeatStatus.BOOKED) {
            seat.reserve();
            seat.markBooked();
        }
        return seat;
    }

    public List<CoachEntity> toCoachEntities(Train train) {
        Map<String, List<Seat>> byCoach = new LinkedHashMap<>();
        for (Seat seat : train.getSeats()) {
            byCoach.computeIfAbsent(seat.getCoachNumber(), k -> new ArrayList<>()).add(seat);
        }
        List<CoachEntity> coaches = new ArrayList<>();
        for (Map.Entry<String, List<Seat>> entry : byCoach.entrySet()) {
            String coachNum = entry.getKey();
            List<Seat> coachSeats = entry.getValue();
            coaches.add(new CoachEntity(
                    train.getTrainId().value() + "-" + coachNum,
                    train.getTrainId().value(),
                    coachNum,
                    coachSeats.getFirst().getTravelClass(),
                    coachSeats.size()
            ));
        }
        return coaches;
    }

    public List<SeatEntity> toSeatEntities(Train train) {
        String trainId = train.getTrainId().value();
        return train.getSeats().stream()
                .map(s -> new SeatEntity(
                        SeatEntity.buildPk(trainId, s.getSeatId().value()),
                        trainId,
                        trainId + "-" + s.getCoachNumber(),
                        s.getSeatId().value(),
                        s.getCoachNumber(),
                        s.getSeatNumber(),
                        s.getTravelClass(),
                        s.getSeatType(),
                        s.getStatus()
                ))
                .toList();
    }

    public List<TrainRouteEntity> toRouteEntities(Train train) {
        List<TrainRouteEntity> list = new ArrayList<>();
        List<RouteStop> stops = train.getRoute().getStops();
        for (int i = 0; i < stops.size(); i++) {
            RouteStop stop = stops.get(i);
            list.add(new TrainRouteEntity(
                    train.getTrainId().value(),
                    stop.station().code(),
                    i + 1,
                    stop.arrivalTime(),
                    stop.departureTime(),
                    stop.distanceFromSourceKm()
            ));
        }
        return list;
    }

    public List<TrainBaseFareEntity> toBaseFareEntities(Train train) {
        return train.getBaseFares().entrySet().stream()
                .map(e -> new TrainBaseFareEntity(
                        train.getTrainId().value(),
                        e.getKey(),
                        e.getValue().getAmountInPaise(),
                        e.getValue().getCurrency().getCurrencyCode()))
                .toList();
    }

    private Station toStation(StationEntity entity) {
        if (entity == null) {
            throw new IllegalStateException("Missing station metadata in database for train mapping");
        }
        return new Station(entity.getStationCode(), entity.getStationName(), entity.getCity());
    }
}
