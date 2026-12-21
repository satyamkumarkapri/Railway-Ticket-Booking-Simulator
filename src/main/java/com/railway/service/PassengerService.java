package com.railway.service;

import com.railway.domain.enums.Gender;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.model.Passenger;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.repository.PassengerRepository;
import com.railway.validation.Contract;

import java.util.List;
import java.util.Optional;

/**
 * Application service managing {@link Passenger} registration and lookup.
 * <p>
 * <b>Design by Contract:</b> validates all inputs before constructing domain entities
 * and ensures saved passengers are persisted via {@link PassengerRepository}.
 */
public class PassengerService {

    private final PassengerRepository passengerRepository;

    public PassengerService(PassengerRepository passengerRepository) {
        this.passengerRepository = Contract.requireNonNull(passengerRepository, "passengerRepository");
    }

    /**
     * Registers and saves a new passenger with a generated {@link PassengerId}.
     */
    public Passenger registerPassenger(String fullName, int age, Gender gender, String rawContactNumber) {
        ContactNumber contactNumber = ContactNumber.of(rawContactNumber);
        Passenger passenger = new Passenger(PassengerId.generate(), fullName, age, gender, contactNumber);
        Passenger saved = passengerRepository.save(passenger);
        Contract.ensure(passengerRepository.findById(saved.getPassengerId()).isPresent(),
                "Registered passenger must be retrievable");
        return saved;
    }

    public Optional<Passenger> findById(PassengerId passengerId) {
        Contract.requireNonNull(passengerId, "passengerId");
        return passengerRepository.findById(passengerId);
    }

    public List<Passenger> getAllPassengers() {
        return passengerRepository.findAll();
    }
}
