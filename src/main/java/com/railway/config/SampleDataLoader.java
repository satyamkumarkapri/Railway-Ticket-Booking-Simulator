package com.railway.config;

import com.railway.domain.enums.Gender;
import com.railway.domain.enums.SeatType;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.Route;
import com.railway.domain.valueobject.RouteStop;
import com.railway.domain.valueobject.Station;
import com.railway.repository.PassengerRepository;
import com.railway.repository.TrainRepository;
import com.railway.validation.Contract;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Loads realistic sample Indian Railways trains, routes, seat inventories, and passengers.
 * Guarantees at least 5 trains, 3+ travel classes, and 24 seats per train.
 */
public final class SampleDataLoader {

    private SampleDataLoader() {
    }

    public static void load(TrainRepository trainRepository, PassengerRepository passengerRepository) {
        Contract.requireNonNull(trainRepository, "trainRepository");
        Contract.requireNonNull(passengerRepository, "passengerRepository");

        LocalDate today = LocalDate.now();

        Station ndls = new Station("NDLS", "New Delhi", "Delhi");
        Station csmt = new Station("CSMT", "Chhatrapati Shivaji Maharaj Terminus", "Mumbai");
        Station hwh = new Station("HWH", "Howrah Junction", "Kolkata");
        Station mas = new Station("MAS", "MGR Chennai Central", "Chennai");
        Station sbc = new Station("SBC", "KSR Bengaluru City", "Bengaluru");
        Station bpl = new Station("BPL", "Bhopal Junction", "Bhopal");
        Station kota = new Station("KOTA", "Kota Junction", "Kota");
        Station cnb = new Station("CNB", "Kanpur Central", "Kanpur");
        Station pnbe = new Station("PNBE", "Patna Junction", "Patna");
        Station ddn = new Station("DDN", "Dehradun", "Dehradun");
        Station ngp = new Station("NGP", "Nagpur Junction", "Nagpur");
        Station brc = new Station("BRC", "Vadodara Junction", "Vadodara");

        // 1. Mumbai Rajdhani Express (12952)
        Route rajdhaniRoute = new Route(List.of(
                new RouteStop(ndls, null, LocalTime.of(16, 55), 0),
                new RouteStop(kota, LocalTime.of(21, 30), LocalTime.of(21, 40), 465),
                new RouteStop(brc, LocalTime.of(3, 50), LocalTime.of(4, 0), 993),
                new RouteStop(csmt, LocalTime.of(8, 35), null, 1384)
        ));
        trainRepository.save(new Train(
                TrainId.of("TRN-12952"),
                "12952",
                "Mumbai Rajdhani Express",
                ndls, csmt, rajdhaniRoute,
                LocalDateTime.of(today, LocalTime.of(16, 55)),
                LocalDateTime.of(today.plusDays(1), LocalTime.of(8, 35)),
                buildOvernightSeats("A1", "B1", "B2"),
                fares(485050L, 295000L, 212550L)
        ));

        // 2. Howrah Rajdhani Express (12302)
        Route howrahRoute = new Route(List.of(
                new RouteStop(ndls, null, LocalTime.of(16, 50), 0),
                new RouteStop(cnb, LocalTime.of(21, 35), LocalTime.of(21, 40), 440),
                new RouteStop(pnbe, LocalTime.of(4, 15), LocalTime.of(4, 25), 998),
                new RouteStop(hwh, LocalTime.of(9, 55), null, 1447)
        ));
        trainRepository.save(new Train(
                TrainId.of("TRN-12302"),
                "12302",
                "Howrah Rajdhani Express",
                ndls, hwh, howrahRoute,
                LocalDateTime.of(today, LocalTime.of(16, 50)),
                LocalDateTime.of(today.plusDays(1), LocalTime.of(9, 55)),
                buildOvernightSeats("H1", "A1", "B1"),
                fares(499000L, 310050L, 224000L)
        ));

        // 3. Tamil Nadu Express (12622)
        Route tnRoute = new Route(List.of(
                new RouteStop(ndls, null, LocalTime.of(21, 5), 0),
                new RouteStop(bpl, LocalTime.of(6, 40), LocalTime.of(6, 50), 701),
                new RouteStop(ngp, LocalTime.of(13, 0), LocalTime.of(13, 10), 1091),
                new RouteStop(mas, LocalTime.of(6, 15), null, 2182)
        ));
        trainRepository.save(new Train(
                TrainId.of("TRN-12622"),
                "12622",
                "Tamil Nadu Express",
                ndls, mas, tnRoute,
                LocalDateTime.of(today, LocalTime.of(21, 5)),
                LocalDateTime.of(today.plusDays(2), LocalTime.of(6, 15)),
                buildMixedSleeperSeats(),
                faresWithSleeper(335000L, 232050L, 86500L)
        ));

        // 4. Brindavan Express (12639) - Daytime route
        Route brindavanRoute = new Route(List.of(
                new RouteStop(mas, null, LocalTime.of(7, 40), 0),
                new RouteStop(sbc, LocalTime.of(13, 40), null, 362)
        ));
        trainRepository.save(new Train(
                TrainId.of("TRN-12639"),
                "12639",
                "Brindavan Express",
                mas, sbc, brindavanRoute,
                LocalDateTime.of(today, LocalTime.of(7, 40)),
                LocalDateTime.of(today, LocalTime.of(13, 40)),
                buildDaytimeSeats(),
                daytimeFares(64550L, 25050L, 145000L)
        ));

        // 5. Dehradun Shatabdi Express (12017)
        Route shatabdiRoute = new Route(List.of(
                new RouteStop(ndls, null, LocalTime.of(6, 45), 0),
                new RouteStop(ddn, LocalTime.of(12, 55), null, 314)
        ));
        trainRepository.save(new Train(
                TrainId.of("TRN-12017"),
                "12017",
                "Dehradun Shatabdi Express",
                ndls, ddn, shatabdiRoute,
                LocalDateTime.of(today, LocalTime.of(6, 45)),
                LocalDateTime.of(today, LocalTime.of(12, 55)),
                buildDaytimeSeats(),
                daytimeFares(87500L, 42050L, 169000L)
        ));

        // Sample passengers
        passengerRepository.save(new Passenger(
                PassengerId.of("PAS-1001"), "Aarav Sharma", 28, Gender.MALE, ContactNumber.of("9876543210")));
        passengerRepository.save(new Passenger(
                PassengerId.of("PAS-1002"), "Priya Nair", 24, Gender.FEMALE, ContactNumber.of("9123456789")));
        passengerRepository.save(new Passenger(
                PassengerId.of("PAS-1003"), "Rohan Verma", 35, Gender.MALE, ContactNumber.of("9988776655")));
    }

    private static List<Seat> buildOvernightSeats(String c1A, String c2A, String c3A) {
        List<Seat> seats = new ArrayList<>();
        SeatType[] berths = {
                SeatType.LOWER, SeatType.MIDDLE, SeatType.UPPER,
                SeatType.SIDE_LOWER, SeatType.SIDE_UPPER, SeatType.LOWER,
                SeatType.UPPER, SeatType.LOWER
        };
        for (int i = 1; i <= 8; i++) {
            seats.add(new Seat(SeatId.of(c1A, i), c1A, i, TravelClass.FIRST_AC, berths[i - 1]));
        }
        for (int i = 1; i <= 8; i++) {
            seats.add(new Seat(SeatId.of(c2A, i), c2A, i, TravelClass.SECOND_AC, berths[i - 1]));
        }
        for (int i = 1; i <= 12; i++) {
            seats.add(new Seat(SeatId.of(c3A, i), c3A, i, TravelClass.THIRD_AC, berths[(i - 1) % berths.length]));
        }
        return seats; // 28 seats total
    }

    private static List<Seat> buildMixedSleeperSeats() {
        List<Seat> seats = new ArrayList<>();
        SeatType[] berths = {
                SeatType.LOWER, SeatType.MIDDLE, SeatType.UPPER,
                SeatType.SIDE_LOWER, SeatType.SIDE_UPPER, SeatType.LOWER,
                SeatType.MIDDLE, SeatType.UPPER
        };
        for (int i = 1; i <= 8; i++) {
            seats.add(new Seat(SeatId.of("A1", i), "A1", i, TravelClass.SECOND_AC, berths[i - 1]));
        }
        for (int i = 1; i <= 8; i++) {
            seats.add(new Seat(SeatId.of("B1", i), "B1", i, TravelClass.THIRD_AC, berths[i - 1]));
        }
        for (int i = 1; i <= 12; i++) {
            seats.add(new Seat(SeatId.of("S1", i), "S1", i, TravelClass.SLEEPER, berths[(i - 1) % berths.length]));
        }
        return seats; // 28 seats total
    }

    private static List<Seat> buildDaytimeSeats() {
        List<Seat> seats = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            SeatType type = (i % 2 == 1) ? SeatType.WINDOW : SeatType.AISLE;
            seats.add(new Seat(SeatId.of("C1", i), "C1", i, TravelClass.CHAIR_CAR, type));
        }
        for (int i = 1; i <= 8; i++) {
            SeatType type = (i % 2 == 1) ? SeatType.WINDOW : SeatType.AISLE;
            seats.add(new Seat(SeatId.of("B1", i), "B1", i, TravelClass.THIRD_AC, type));
        }
        for (int i = 1; i <= 4; i++) {
            SeatType type = (i % 2 == 1) ? SeatType.WINDOW : SeatType.AISLE;
            seats.add(new Seat(SeatId.of("A1", i), "A1", i, TravelClass.SECOND_AC, type));
        }
        return seats; // 24 seats total
    }

    private static Map<TravelClass, Money> fares(long firstAcPaise, long secondAcPaise, long thirdAcPaise) {
        EnumMap<TravelClass, Money> map = new EnumMap<>(TravelClass.class);
        map.put(TravelClass.FIRST_AC, Money.nonNegativePaise(firstAcPaise));
        map.put(TravelClass.SECOND_AC, Money.nonNegativePaise(secondAcPaise));
        map.put(TravelClass.THIRD_AC, Money.nonNegativePaise(thirdAcPaise));
        return map;
    }

    private static Map<TravelClass, Money> faresWithSleeper(long secondAcPaise, long thirdAcPaise, long sleeperPaise) {
        EnumMap<TravelClass, Money> map = new EnumMap<>(TravelClass.class);
        map.put(TravelClass.SECOND_AC, Money.nonNegativePaise(secondAcPaise));
        map.put(TravelClass.THIRD_AC, Money.nonNegativePaise(thirdAcPaise));
        map.put(TravelClass.SLEEPER, Money.nonNegativePaise(sleeperPaise));
        return map;
    }

    private static Map<TravelClass, Money> daytimeFares(long chairCarPaise, long thirdAcPaise, long secondAcPaise) {
        EnumMap<TravelClass, Money> map = new EnumMap<>(TravelClass.class);
        map.put(TravelClass.CHAIR_CAR, Money.nonNegativePaise(chairCarPaise));
        map.put(TravelClass.THIRD_AC, Money.nonNegativePaise(thirdAcPaise));
        map.put(TravelClass.SECOND_AC, Money.nonNegativePaise(secondAcPaise));
        return map;
    }
}
