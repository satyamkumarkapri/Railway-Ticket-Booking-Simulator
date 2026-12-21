package com.railway.allocator;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.validation.Contract;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Allocates seats prioritizing the passenger's requested coach and/or berth/seat type.
 * If not enough preferred seats are available, gracefully falls back to remaining available seats
 * in the same travel class while reporting what was matched.
 */
public class PreferenceBasedSeatAllocator implements SeatAllocator {

    private static final Comparator<Seat> COACH_AND_NUMBER =
            Comparator.comparing(Seat::getCoachNumber).thenComparingInt(Seat::getSeatNumber);

    @Override
    public String name() {
        return "Preference-Based Seat Allocator";
    }

    @Override
    public AllocationResult allocateSeats(Train train,
                                          TravelClass travelClass,
                                          int seatCount,
                                          SeatPreference preference) {
        Contract.requireNonNull(train, "train");
        Contract.requireNonNull(travelClass, "travelClass");
        Contract.require(seatCount > 0, "seatCount must be greater than 0");
        Contract.requireNonNull(preference, "preference");

        List<Seat> available = findAvailableSeats(train, travelClass);
        if (available.size() < seatCount) {
            return new AllocationResult.Failure(
                    "Only " + available.size() + " seat(s) available in " + travelClass
                            + ", but " + seatCount + " requested on train " + train.getTrainNumber());
        }

        // Priority tiers:
        // 1. Both preferred coach and preferred seat type match
        // 2. Preferred seat type matches
        // 3. Preferred coach matches
        // 4. Any remaining available seat
        List<Seat> prioritized = available.stream()
                .sorted(Comparator
                        .comparingInt((Seat s) -> score(s, preference))
                        .reversed()
                        .thenComparing(COACH_AND_NUMBER))
                .toList();

        List<Seat> chosen = new ArrayList<>(prioritized.subList(0, seatCount));
        long exactMatches = chosen.stream().filter(s -> isFullMatch(s, preference)).count();
        chosen.forEach(Seat::reserve);

        String note;
        if (!preference.hasPreferences()) {
            note = "No preference specified; allocated best available seats";
        } else if (exactMatches == seatCount) {
            note = "All " + seatCount + " seat(s) matched requested preference";
        } else if (exactMatches > 0) {
            note = exactMatches + " of " + seatCount + " seat(s) matched preference; remainder filled from best available";
        } else {
            note = "Preferred seat(s) unavailable; allocated closest available seat(s)";
        }

        Contract.ensure(chosen.size() == seatCount, "Must reserve exactly requested seat count");
        return new AllocationResult.Success(chosen, note);
    }

    private int score(Seat seat, SeatPreference preference) {
        int score = 0;
        if (preference.getPreferredCoach().isPresent()
                && seat.getCoachNumber().equalsIgnoreCase(preference.getPreferredCoach().get())) {
            score += 2;
        }
        if (preference.getPreferredSeatType().isPresent()
                && seat.getSeatType() == preference.getPreferredSeatType().get()) {
            score += 4;
        }
        return score;
    }

    private boolean isFullMatch(Seat seat, SeatPreference preference) {
        boolean coachMatches = preference.getPreferredCoach()
                .map(c -> seat.getCoachNumber().equalsIgnoreCase(c))
                .orElse(true);
        boolean typeMatches = preference.getPreferredSeatType()
                .map(t -> seat.getSeatType() == t)
                .orElse(true);
        return coachMatches && typeMatches;
    }

    @Override
    public void releaseSeats(Train train, Collection<? extends Seat> seats) {
        Contract.requireNonNull(train, "train");
        Contract.requireNonNull(seats, "seats");

        for (Seat seat : seats) {
            if (seat == null) {
                continue;
            }
            Seat managed = train.findSeat(seat.getSeatId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Seat " + seat.getSeatId() + " does not belong to train " + train.getTrainNumber()));
            if (!managed.isAvailable()) {
                managed.release();
            }
            Contract.ensure(managed.isAvailable(), "Released seat must be AVAILABLE");
        }
    }

    @Override
    public List<Seat> findAvailableSeats(Train train, TravelClass travelClass) {
        Contract.requireNonNull(train, "train");
        Contract.requireNonNull(travelClass, "travelClass");
        return train.getAvailableSeatsByClass(travelClass).stream()
                .sorted(COACH_AND_NUMBER)
                .toList();
    }

    @Override
    public boolean isSeatAvailable(Train train, SeatId seatId) {
        Contract.requireNonNull(train, "train");
        Contract.requireNonNull(seatId, "seatId");
        return train.findSeat(seatId).map(Seat::isAvailable).orElse(false);
    }
}
