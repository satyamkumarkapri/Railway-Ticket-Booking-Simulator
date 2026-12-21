package com.railway.service;

import com.railway.allocator.SeatAllocator;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.exception.TrainNotFoundException;
import com.railway.repository.TrainRepository;
import com.railway.validation.Contract;

import java.util.List;

/**
 * Application service providing train discovery, route inspection, and seat availability queries.
 */
public class TrainService {

    private final TrainRepository trainRepository;
    private final SeatAllocator seatAllocator;

    public TrainService(TrainRepository trainRepository, SeatAllocator seatAllocator) {
        this.trainRepository = Contract.requireNonNull(trainRepository, "trainRepository");
        this.seatAllocator = Contract.requireNonNull(seatAllocator, "seatAllocator");
    }

    public List<Train> getAllTrains() {
        return trainRepository.findAll();
    }

    public Train getTrainByNumber(String trainNumber) {
        String normalized = Contract.requireNonBlank(trainNumber, "trainNumber");
        return trainRepository.findByTrainNumber(normalized)
                .orElseThrow(() -> new TrainNotFoundException("No train found with number: " + normalized));
    }

    public Train getTrainById(TrainId trainId) {
        Contract.requireNonNull(trainId, "trainId");
        return trainRepository.findById(trainId)
                .orElseThrow(() -> new TrainNotFoundException("No train found with ID: " + trainId));
    }

    public List<Train> searchTrainsByRoute(String sourceQuery, String destinationQuery) {
        Contract.requireNonBlank(sourceQuery, "sourceQuery");
        Contract.requireNonBlank(destinationQuery, "destinationQuery");
        return trainRepository.findByRoute(sourceQuery, destinationQuery);
    }

    public List<Train> searchTrains(String keyword) {
        return trainRepository.search(keyword);
    }

    public List<Seat> getAvailableSeats(Train train, TravelClass travelClass) {
        Contract.requireNonNull(train, "train");
        Contract.requireNonNull(travelClass, "travelClass");
        return seatAllocator.findAvailableSeats(train, travelClass);
    }
}
