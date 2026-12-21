package com.railway.domain;

import com.railway.domain.enums.SeatType;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.Route;
import com.railway.domain.valueobject.RouteStop;
import com.railway.domain.valueobject.Station;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TrainTest {

    private final Station ndls = new Station("NDLS", "New Delhi", "Delhi");
    private final Station csmt = new Station("CSMT", "Mumbai CSMT", "Mumbai");
    private final Station kota = new Station("KOTA", "Kota Junction", "Kota");

    private Route validRoute() {
        return new Route(List.of(
                new RouteStop(ndls, null, LocalTime.of(16, 0), 0),
                new RouteStop(kota, LocalTime.of(21, 0), LocalTime.of(21, 10), 465),
                new RouteStop(csmt, LocalTime.of(8, 0), null, 1384)
        ));
    }

    private List<Seat> validSeats() {
        return List.of(
                new Seat(SeatId.of("B1", 1), "B1", 1, TravelClass.THIRD_AC, SeatType.LOWER),
                new Seat(SeatId.of("B1", 2), "B1", 2, TravelClass.THIRD_AC, SeatType.UPPER)
        );
    }

    @Test
    void createValidTrain() {
        LocalDate d = LocalDate.now();
        Train train = new Train(
                TrainId.of("TRN-1"),
                "12952",
                "Mumbai Rajdhani",
                ndls, csmt, validRoute(),
                LocalDateTime.of(d, LocalTime.of(16, 0)),
                LocalDateTime.of(d.plusDays(1), LocalTime.of(8, 0)),
                validSeats(),
                Map.of(TravelClass.THIRD_AC, Money.ofRupees(2100))
        );

        assertEquals("12952", train.getTrainNumber());
        assertEquals(2, train.getTotalSeatCount());
        assertEquals(1384, train.getRoute().getTotalDistanceKm());
    }

    @Test
    void rejectIdenticalSourceAndDestination() {
        LocalDate d = LocalDate.now();
        assertThrows(IllegalArgumentException.class, () ->
                new Train(
                        TrainId.generate(), "12952", "Invalid Train",
                        ndls, ndls, validRoute(),
                        LocalDateTime.of(d, LocalTime.of(10, 0)),
                        LocalDateTime.of(d, LocalTime.of(18, 0)),
                        validSeats(),
                        Map.of(TravelClass.THIRD_AC, Money.ofRupees(1000))
                ));
    }

    @Test
    void rejectDepartureAfterArrival() {
        LocalDate d = LocalDate.now();
        assertThrows(IllegalArgumentException.class, () ->
                new Train(
                        TrainId.generate(), "12952", "Time Travel Express",
                        ndls, csmt, validRoute(),
                        LocalDateTime.of(d, LocalTime.of(18, 0)),
                        LocalDateTime.of(d, LocalTime.of(10, 0)),
                        validSeats(),
                        Map.of(TravelClass.THIRD_AC, Money.ofRupees(1000))
                ));
    }

    @Test
    void rejectDuplicateSeatIds() {
        LocalDate d = LocalDate.now();
        List<Seat> duplicates = List.of(
                new Seat(SeatId.of("B1", 1), "B1", 1, TravelClass.THIRD_AC, SeatType.LOWER),
                new Seat(SeatId.of("B1", 1), "B1", 1, TravelClass.THIRD_AC, SeatType.UPPER)
        );
        assertThrows(IllegalArgumentException.class, () ->
                new Train(
                        TrainId.generate(), "12952", "Duplicate Seat Express",
                        ndls, csmt, validRoute(),
                        LocalDateTime.of(d, LocalTime.of(10, 0)),
                        LocalDateTime.of(d, LocalTime.of(20, 0)),
                        duplicates,
                        Map.of(TravelClass.THIRD_AC, Money.ofRupees(1000))
                ));
    }

    @Test
    void rejectInvalidRouteWithNonIncreasingDistanceOrDuplicateStation() {
        assertThrows(IllegalArgumentException.class, () -> new Route(List.of(
                new RouteStop(ndls, null, LocalTime.of(10, 0), 0),
                new RouteStop(kota, LocalTime.of(14, 0), LocalTime.of(14, 10), 500),
                new RouteStop(csmt, LocalTime.of(20, 0), null, 400)
        )));

        assertThrows(IllegalArgumentException.class, () -> new Route(List.of(
                new RouteStop(ndls, null, LocalTime.of(10, 0), 0),
                new RouteStop(ndls, LocalTime.of(14, 0), null, 100)
        )));
    }

    @Test
    void getSeatsReturnsDefensiveCopy() {
        LocalDate d = LocalDate.now();
        Train train = new Train(
                TrainId.of("TRN-1"), "12952", "Mumbai Rajdhani",
                ndls, csmt, validRoute(),
                LocalDateTime.of(d, LocalTime.of(16, 0)),
                LocalDateTime.of(d.plusDays(1), LocalTime.of(8, 0)),
                validSeats(),
                Map.of(TravelClass.THIRD_AC, Money.ofRupees(2100))
        );

        List<Seat> seats = train.getSeats();
        assertThrows(UnsupportedOperationException.class, () ->
                seats.add(new Seat(SeatId.of("B1", 99), "B1", 99, TravelClass.THIRD_AC, SeatType.LOWER)));
        assertEquals(2, train.getTotalSeatCount());
    }
}
