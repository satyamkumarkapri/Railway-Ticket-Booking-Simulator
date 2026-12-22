package com.railway.infrastructure.persistence.repository;

import com.railway.infrastructure.persistence.entity.IdempotencyRecordEntity;
import com.railway.infrastructure.persistence.jpa.IdempotencyRecordJpaRepository;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.idempotency.IdempotencyRecord;
import com.railway.payment.idempotency.IdempotencyStore;
import com.railway.validation.Contract;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * PostgreSQL/JPA-backed {@link IdempotencyStore} enforced by primary key uniqueness on {@code idempotency_key}.
 */
@Repository
public class JpaIdempotencyStore implements IdempotencyStore {

    private final IdempotencyRecordJpaRepository jpaRepository;

    public JpaIdempotencyStore(IdempotencyRecordJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ReservationOutcome reserve(IdempotencyKey key, String fingerprint, Instant now) {
        Contract.requireNonNull(key, "key");
        Contract.requireNonBlank(fingerprint, "fingerprint");
        Contract.requireNonNull(now, "now");

        Optional<IdempotencyRecordEntity> existingOpt = jpaRepository.findById(key.value());
        if (existingOpt.isPresent()) {
            return evaluateExisting(toDomain(existingOpt.get()), fingerprint);
        }

        IdempotencyRecordEntity fresh = new IdempotencyRecordEntity(
                key.value(),
                "PAYMENT",
                fingerprint,
                IdempotencyRecord.Status.IN_PROGRESS,
                null,
                now,
                now
        );
        try {
            IdempotencyRecordEntity saved = jpaRepository.saveAndFlush(fresh);
            return new ReservationOutcome.Acquired(toDomain(saved));
        } catch (DataIntegrityViolationException race) {
            IdempotencyRecord existing = jpaRepository.findById(key.value())
                    .map(this::toDomain)
                    .orElseThrow(() -> race);
            return evaluateExisting(existing, fingerprint);
        }
    }

    @Override
    @Transactional
    public void markCompleted(IdempotencyKey key, String resourceId, Instant now) {
        Contract.requireNonNull(key, "key");
        jpaRepository.findById(key.value()).ifPresent(entity -> {
            entity.markCompleted(resourceId, now != null ? now : Instant.now());
            jpaRepository.saveAndFlush(entity);
        });
    }

    @Override
    @Transactional
    public void release(IdempotencyKey key) {
        if (key != null && jpaRepository.existsById(key.value())) {
            jpaRepository.deleteById(key.value());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IdempotencyRecord> find(IdempotencyKey key) {
        if (key == null) {
            return Optional.empty();
        }
        return jpaRepository.findById(key.value()).map(this::toDomain);
    }

    private ReservationOutcome evaluateExisting(IdempotencyRecord existing, String incomingFingerprint) {
        if (!existing.fingerprint().equals(incomingFingerprint)) {
            return new ReservationOutcome.Conflict(existing, incomingFingerprint);
        }
        return new ReservationOutcome.ExistingMatch(existing);
    }

    private IdempotencyRecord toDomain(IdempotencyRecordEntity e) {
        return new IdempotencyRecord(
                IdempotencyKey.of(e.getIdempotencyKey()),
                e.getRequestFingerprint(),
                e.getStatus(),
                e.getResourceId(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }
}
