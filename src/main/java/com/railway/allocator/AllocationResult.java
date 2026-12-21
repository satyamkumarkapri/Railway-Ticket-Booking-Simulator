package com.railway.allocator;

import com.railway.domain.model.Seat;
import com.railway.validation.Contract;

import java.util.List;

/**
 * Sealed result type returned by {@link SeatAllocator#allocateSeats}.
 * Eliminates ambiguous null or empty-list returns.
 */
public sealed interface AllocationResult permits AllocationResult.Success, AllocationResult.Failure {

    boolean isSuccess();

    record Success(List<Seat> seats, String strategyNote) implements AllocationResult {
        public Success {
            Contract.requireNonNull(seats, "seats");
            Contract.require(!seats.isEmpty(), "Successful allocation must contain at least one seat");
            seats = List.copyOf(seats);
            strategyNote = strategyNote == null ? "" : strategyNote;
        }

        @Override
        public boolean isSuccess() {
            return true;
        }
    }

    record Failure(String reason) implements AllocationResult {
        public Failure {
            reason = Contract.requireNonBlank(reason, "failure reason");
        }

        @Override
        public boolean isSuccess() {
            return false;
        }
    }
}
