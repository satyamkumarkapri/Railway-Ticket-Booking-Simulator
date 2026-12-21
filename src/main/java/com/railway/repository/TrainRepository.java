package com.railway.repository;

import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Train;

import java.util.List;
import java.util.Optional;

/**
 * Repository contract for {@link Train} aggregates.
 * <p>
 * <b>Invariants:</b>
 * <ul>
 *     <li>Every stored train has a unique {@link TrainId}.</li>
 *     <li>Every stored train has a unique train number.</li>
 * </ul>
 */
public interface TrainRepository extends Repository<Train, TrainId> {

    /**
     * Saves a train while enforcing unique train number constraint.
     *
     * @throws IllegalArgumentException if a different train already uses the same train number
     */
    @Override
    Train save(Train train);

    /**
     * Finds a train by its unique train number.
     * Precondition: {@code trainNumber} must not be null or blank.
     */
    Optional<Train> findByTrainNumber(String trainNumber);

    /**
     * Checks whether a train number is already registered.
     */
    boolean existsByTrainNumber(String trainNumber);

    /**
     * Searches trains whose route connects {@code sourceQuery} to {@code destinationQuery}
     * (matching station code, name, or city).
     */
    List<Train> findByRoute(String sourceQuery, String destinationQuery);

    /**
     * Searches trains by partial name, train number, or station code/city keyword.
     */
    List<Train> search(String keyword);
}
