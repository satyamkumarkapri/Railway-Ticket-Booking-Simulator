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
 * Allocates the first available seats in sequential coach and seat number order.
 */
public class SequentialSeatAllocator implements SeatAllocator {

    private static final Comparator<Seat> SEQUENTIAL_ORDER =
            Comparator.comparing(Seat::getCoachNumber).thenComparingInt(Seat::getSeatNumber);

    @Override
    public String name() {
        return "Sequential Seat Allocator";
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

        List<Seat> chosen = new ArrayList<>(available.subList(0, seatCount));
        chosen.forEach(Seat::reserve);

        Contract.ensure(chosen.size() == seatCount, "Must reserve exactly requested seat count");
        return new AllocationResult.Success(chosen, "Allocated sequentially in coach/seat order");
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
                .sorted(SEQUENTIAL_ORDER)
                .toList();
    }

    @Override
    public boolean isSeatAvailable(Train train, SeatId seatId) {
        Contract.requireNonNull(train, "train");
        Contract.requireNonNull(seatId, "seatId");
        return train.findSeat(seatId).map(Seat::isAvailable).orElse(false);
    }
}
