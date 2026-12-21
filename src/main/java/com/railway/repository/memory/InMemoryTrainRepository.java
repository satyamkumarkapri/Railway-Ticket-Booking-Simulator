package com.railway.repository.memory;

import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Train;
import com.railway.repository.TrainRepository;
import com.railway.validation.Contract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory implementation of {@link TrainRepository} for Part 1.
 */
public class InMemoryTrainRepository implements TrainRepository {

    private final Map<TrainId, Train> byId = new LinkedHashMap<>();
    private final Map<String, TrainId> idByTrainNumber = new LinkedHashMap<>();

    @Override
    public Train save(Train train) {
        Contract.requireNonNull(train, "train");
        TrainId existingId = idByTrainNumber.get(train.getTrainNumber());
        Contract.require(existingId == null || existingId.equals(train.getTrainId()),
                "Duplicate train number: " + train.getTrainNumber());

        Train previous = byId.put(train.getTrainId(), train);
        if (previous != null && !previous.getTrainNumber().equals(train.getTrainNumber())) {
            idByTrainNumber.remove(previous.getTrainNumber());
        }
        idByTrainNumber.put(train.getTrainNumber(), train.getTrainId());
        Contract.ensure(findById(train.getTrainId()).isPresent(), "Saved train must be retrievable by ID");
        return train;
    }

    @Override
    public Optional<Train> findById(TrainId id) {
        Contract.requireNonNull(id, "trainId");
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<Train> findByTrainNumber(String trainNumber) {
        String normalized = Contract.requireNonBlank(trainNumber, "trainNumber");
        TrainId id = idByTrainNumber.get(normalized);
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id));
    }

    @Override
    public boolean existsByTrainNumber(String trainNumber) {
        if (trainNumber == null || trainNumber.isBlank()) {
            return false;
        }
        return idByTrainNumber.containsKey(trainNumber.trim());
    }

    @Override
    public List<Train> findByRoute(String sourceQuery, String destinationQuery) {
        String src = Contract.requireNonBlank(sourceQuery, "sourceQuery");
        String dest = Contract.requireNonBlank(destinationQuery, "destinationQuery");
        return byId.values().stream()
                .filter(train -> train.getRoute().connects(src, dest))
                .toList();
    }

    @Override
    public List<Train> search(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return findAll();
        }
        String query = keyword.trim().toLowerCase();
        return byId.values().stream()
                .filter(train -> train.getTrainNumber().toLowerCase().contains(query)
                        || train.getTrainName().toLowerCase().contains(query)
                        || train.getSource().code().toLowerCase().contains(query)
                        || train.getSource().city().toLowerCase().contains(query)
                        || train.getDestination().code().toLowerCase().contains(query)
                        || train.getDestination().city().toLowerCase().contains(query)
                        || train.getRoute().containsStation(query))
                .toList();
    }

    @Override
    public List<Train> findAll() {
        return Collections.unmodifiableList(new ArrayList<>(byId.values()));
    }

    @Override
    public boolean deleteById(TrainId id) {
        Contract.requireNonNull(id, "trainId");
        Train removed = byId.remove(id);
        if (removed != null) {
            idByTrainNumber.remove(removed.getTrainNumber());
            return true;
        }
        return false;
    }
}
