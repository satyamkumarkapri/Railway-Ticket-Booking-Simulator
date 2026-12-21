package com.railway.allocator;

import com.railway.contract.SeatAllocatorContractTest;
import com.railway.domain.enums.SeatType;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Seat;
import com.railway.domain.valueobject.SeatPreference;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PreferenceBasedSeatAllocatorTest extends SeatAllocatorContractTest {

    @Override
    protected SeatAllocator createAllocator() {
        return new PreferenceBasedSeatAllocator();
    }

    @Test
    void prioritizesRequestedSeatTypeWhenAvailable() {
        SeatPreference pref = SeatPreference.ofSeatType(SeatType.LOWER);
        AllocationResult result = allocator.allocateSeats(train, TravelClass.THIRD_AC, 2, pref);

        assertInstanceOf(AllocationResult.Success.class, result);
        List<Seat> seats = ((AllocationResult.Success) result).seats();
        assertTrue(seats.stream().allMatch(s -> s.getSeatType() == SeatType.LOWER));
    }
}
