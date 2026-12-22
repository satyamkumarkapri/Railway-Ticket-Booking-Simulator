package com.railway.infrastructure.persistence.repository;

import com.railway.domain.identifier.PassengerId;
import com.railway.domain.model.Passenger;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.infrastructure.persistence.entity.PassengerEntity;
import com.railway.infrastructure.persistence.jpa.PassengerJpaRepository;
import com.railway.infrastructure.persistence.mapper.PassengerMapper;
import com.railway.repository.PassengerRepository;
import com.railway.validation.Contract;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaPassengerRepositoryAdapter implements PassengerRepository {

    private final PassengerJpaRepository jpaRepository;
    private final PassengerMapper mapper;

    public JpaPassengerRepositoryAdapter(PassengerJpaRepository jpaRepository, PassengerMapper mapper) {
        this.jpaRepository = jpaRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public Passenger save(Passenger passenger) {
        Contract.requireNonNull(passenger, "passenger");
        PassengerEntity entity = jpaRepository.findById(passenger.getPassengerId().value())
                .map(existing -> {
                    existing.updateProfile(
                            passenger.getFullName(),
                            passenger.getAge(),
                            passenger.getGender(),
                            passenger.getContactNumber().value()
                    );
                    return existing;
                })
                .orElseGet(() -> new PassengerEntity(
                        passenger.getPassengerId().value(),
                        passenger.getFullName(),
                        passenger.getAge(),
                        passenger.getGender(),
                        passenger.getContactNumber().value(),
                        Instant.now()
                ));
        PassengerEntity saved = jpaRepository.saveAndFlush(entity);
        return mapper.toDomain(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Passenger> findById(PassengerId id) {
        Contract.requireNonNull(id, "passengerId");
        return jpaRepository.findById(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Passenger> findByContactNumber(ContactNumber contactNumber) {
        Contract.requireNonNull(contactNumber, "contactNumber");
        return jpaRepository.findByContactNumber(contactNumber.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Passenger> findAll() {
        return jpaRepository.findAll().stream().map(mapper::toDomain).toList();
    }

    @Override
    @Transactional
    public boolean deleteById(PassengerId id) {
        Contract.requireNonNull(id, "passengerId");
        if (!jpaRepository.existsById(id.value())) {
            return false;
        }
        jpaRepository.deleteById(id.value());
        return true;
    }
}
