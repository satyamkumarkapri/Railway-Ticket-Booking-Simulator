package com.railway.contract;

import com.railway.allocator.AllocationResult;
import com.railway.allocator.SeatAllocator;
import com.railway.config.SampleDataLoader;
import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.repository.memory.InMemoryPassengerRepository;
import com.railway.repository.memory.InMemoryTrainRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Shared LSP / Design-by-Contract test suite that EVERY {@link SeatAllocator}
 * implementation must pass.
 */
public abstract class SeatAllocatorContractTest {

    protected SeatAllocator allocator;
    protected Train train;

    protected abstract SeatAllocator createAllocator();

    @BeforeEach
    void setUp() {
        allocator = createAllocator();
        var trainRepo = new InMemoryTrainRepository();
        var passengerRepo = new InMemoryPassengerRepository();
        SampleDataLoader.load(trainRepo, passengerRepo);
        train = trainRepo.findByTrainNumber("12952").orElseThrow();
    }

    @Test
    void allocatesExactNumberOfDistinctSeatsInRequestedClass() {
        AllocationResult result = allocator.allocateSeats(train, TravelClass.THIRD_AC, 3, SeatPreference.any());
        assertInstanceOf(AllocationResult.Success.class, result);

        List<Seat> seats = ((AllocationResult.Success) result).seats();
        assertEquals(3, seats.size());
        Set<Seat> distinct = new HashSet<>(seats);
        assertEquals(3, distinct.size());

        for (Seat seat : seats) {
            assertEquals(TravelClass.THIRD_AC, seat.getTravelClass());
            assertEquals(SeatStatus.RESERVED, seat.getStatus());
            assertFalse(allocator.isSeatAvailable(train, seat.getSeatId()));
        }
    }

    @Test
    void neverAllocatesAlreadyAllocatedSeat() {
        AllocationResult first = allocator.allocateSeats(train, TravelClass.FIRST_AC, 4, SeatPreference.any());
        AllocationResult second = allocator.allocateSeats(train, TravelClass.FIRST_AC, 4, SeatPreference.any());
        assertTrue(first.isSuccess());
        assertTrue(second.isSuccess());

        List<Seat> firstSeats = ((AllocationResult.Success) first).seats();
        List<Seat> secondSeats = ((AllocationResult.Success) second).seats();
        for (Seat s : firstSeats) {
            assertFalse(secondSeats.contains(s), "Seat allocated twice: " + s.getSeatId());
        }
    }

    @Test
    void failsAtomicallyWhenNotEnoughSeatsAreAvailable() {
        int availableBefore = allocator.findAvailableSeats(train, TravelClass.FIRST_AC).size();
        AllocationResult result = allocator.allocateSeats(train, TravelClass.FIRST_AC, availableBefore + 1, SeatPreference.any());

        assertInstanceOf(AllocationResult.Failure.class, result);
        int availableAfter = allocator.findAvailableSeats(train, TravelClass.FIRST_AC).size();
        assertEquals(availableBefore, availableAfter);
    }

    @Test
    void releasesSeatsCorrectlyAndMakesThemBookableAgain() {
        AllocationResult result = allocator.allocateSeats(train, TravelClass.SECOND_AC, 2, SeatPreference.any());
        List<Seat> seats = ((AllocationResult.Success) result).seats();

        allocator.releaseSeats(train, seats);
        for (Seat seat : seats) {
            assertEquals(SeatStatus.AVAILABLE, seat.getStatus());
            assertTrue(allocator.isSeatAvailable(train, seat.getSeatId()));
        }
    }

    @Test
    void rejectsNonPositiveSeatCountPrecondition() {
        assertThrows(IllegalArgumentException.class, () ->
                allocator.allocateSeats(train, TravelClass.THIRD_AC, 0, SeatPreference.any()));
    }
}
