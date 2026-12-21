package com.railway.allocator;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.SeatPreference;

import java.util.Collection;
import java.util.List;

/**
 * Strategy contract for allocating and releasing seats on a {@link Train}.
 * <p>
 * All implementations must satisfy the Liskov Substitution Principle (LSP) and pass the
 * shared {@code SeatAllocatorContractTest} suite.
 * <p>
 * <b>Class Invariants:</b>
 * <ul>
 *     <li>Never allocates a seat that is not {@code AVAILABLE}.</li>
 *     <li>Never allocates duplicate seats in the same request.</li>
 *     <li>Never allocates seats belonging to a different {@link TravelClass}.</li>
 * </ul>
 */
public interface SeatAllocator {

    /**
     * Human-readable strategy name.
     */
    String name();

    /**
     * Allocates {@code seatCount} available seats of the requested {@code travelClass},
     * marking them {@code RESERVED}.
     * <p>
     * <b>Preconditions:</b>
     * <ul>
     *     <li>{@code train != null}</li>
     *     <li>{@code travelClass != null}</li>
     *     <li>{@code seatCount > 0}</li>
     *     <li>{@code preference != null} (use {@link SeatPreference#any()} when none)</li>
     * </ul>
     * <b>Postconditions:</b>
     * <ul>
     *     <li>On {@link AllocationResult.Success}: returns exactly {@code seatCount} distinct seats,
     *         all of {@code travelClass}, all transitioned from {@code AVAILABLE} to {@code RESERVED}.</li>
     *     <li>On {@link AllocationResult.Failure}: no seat status is mutated (atomic failure).</li>
     * </ul>
     */
    AllocationResult allocateSeats(Train train,
                                   TravelClass travelClass,
                                   int seatCount,
                                   SeatPreference preference);

    /**
     * Releases previously allocated seats back to {@code AVAILABLE}.
     * Demonstrates PECS (Producer Extends): accepts any {@code Collection<? extends Seat>}.
     * <p>
     * <b>Preconditions:</b>
     * <ul>
     *     <li>{@code train != null}</li>
     *     <li>{@code seats != null}</li>
     * </ul>
     * <b>Postconditions:</b>
     * <ul>
     *     <li>Every non-available seat in {@code seats} belonging to {@code train} becomes {@code AVAILABLE}.</li>
     * </ul>
     */
    void releaseSeats(Train train, Collection<? extends Seat> seats);

    /**
     * Returns all currently available seats in {@code train} for the specified {@code travelClass}.
     * <p>
     * <b>Preconditions:</b> {@code train != null && travelClass != null}.
     * <b>Postconditions:</b> returned list is unmodifiable and every seat has status {@code AVAILABLE}.
     */
    List<Seat> findAvailableSeats(Train train, TravelClass travelClass);

    /**
     * Checks whether the specified seat exists in {@code train} and is currently {@code AVAILABLE}.
     * <p>
     * <b>Preconditions:</b> {@code train != null && seatId != null}.
     */
    boolean isSeatAvailable(Train train, SeatId seatId);
}
