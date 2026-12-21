package com.railway.repository.memory;

import com.railway.domain.identifier.PassengerId;
import com.railway.domain.model.Passenger;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.repository.PassengerRepository;
import com.railway.validation.Contract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory implementation of {@link PassengerRepository} for Part 1.
 */
public class InMemoryPassengerRepository implements PassengerRepository {

    private final Map<PassengerId, Passenger> byId = new LinkedHashMap<>();

    @Override
    public Passenger save(Passenger passenger) {
        Contract.requireNonNull(passenger, "passenger");
        byId.put(passenger.getPassengerId(), passenger);
        return passenger;
    }

    @Override
    public Optional<Passenger> findById(PassengerId id) {
        Contract.requireNonNull(id, "passengerId");
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<Passenger> findByContactNumber(ContactNumber contactNumber) {
        Contract.requireNonNull(contactNumber, "contactNumber");
        return byId.values().stream()
                .filter(p -> p.getContactNumber().equals(contactNumber))
                .findFirst();
    }

    @Override
    public List<Passenger> findAll() {
        return Collections.unmodifiableList(new ArrayList<>(byId.values()));
    }

    @Override
    public boolean deleteById(PassengerId id) {
        Contract.requireNonNull(id, "passengerId");
        return byId.remove(id) != null;
    }
}
