package com.railway.infrastructure.locking;

import com.railway.domain.enums.SeatStatus;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Demonstrates Optimistic Locking via JPA {@code @Version} on {@link SeatEntity}.
 * Concurrent updates to the same seat row trigger {@link ObjectOptimisticLockingFailureException}
 * when Hibernate executes {@code UPDATE seats SET ..., version = version + 1 WHERE seat_pk = ? AND version = ?}.
 */
@Service
public class OptimisticSeatAllocatorService {

    private static final Logger log = LoggerFactory.getLogger(OptimisticSeatAllocatorService.class);

    private final SeatJpaRepository seatJpa;
    private final TransactionTemplate txTemplate;
    private final int maxRetries;

    public OptimisticSeatAllocatorService(
            SeatJpaRepository seatJpa,
            PlatformTransactionManager txManager,
            @Value("${railway.infrastructure.concurrency.optimistic-lock-retries:3}") int maxRetries) {
        this.seatJpa = seatJpa;
        this.txTemplate = new TransactionTemplate(txManager);
        this.txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.maxRetries = Math.max(1, maxRetries);
    }

    /**
     * Attempts once to book a specific seat using optimistic locking; throws
     * {@link ObjectOptimisticLockingFailureException} if a concurrent transaction updated it first.
     */
    public SeatEntity bookSeatOptimisticallyOnce(String seatPk) {
        Contract.requireNonBlank(seatPk, "seatPk");
        return txTemplate.execute(status -> {
            SeatEntity seat = seatJpa.findById(seatPk)
                    .orElseThrow(() -> new IllegalArgumentException("Seat not found: " + seatPk));
            if (seat.getStatus() != SeatStatus.AVAILABLE) {
                throw new IllegalStateException("Seat " + seatPk + " is not AVAILABLE (" + seat.getStatus() + ")");
            }
            seat.setStatus(SeatStatus.BOOKED);
            return seatJpa.saveAndFlush(seat);
        });
    }

    /**
     * Demonstrates optimistic conflict detection with bounded retry: retries on stale version
     * conflicts up to {@code maxRetries}, and rejects cleanly if the seat was claimed or retries exhaust.
     */
    public OptimisticAllocationOutcome bookSeatWithRetry(String seatPk) {
        Contract.requireNonBlank(seatPk, "seatPk");
        int attempts = 0;
        while (attempts < maxRetries) {
            attempts++;
            try {
                SeatEntity booked = bookSeatOptimisticallyOnce(seatPk);
                return new OptimisticAllocationOutcome(true, attempts, booked.getVersion(),
                        "Booked seat " + seatPk + " on attempt " + attempts);
            } catch (ObjectOptimisticLockingFailureException conflict) {
                log.warn("Optimistic lock conflict on seat={} (attempt {}/{})", seatPk, attempts, maxRetries);
                if (attempts >= maxRetries) {
                    return new OptimisticAllocationOutcome(false, attempts, -1L,
                            "Rejected after " + attempts + " optimistic lock conflicts");
                }
            } catch (IllegalStateException unavailable) {
                return new OptimisticAllocationOutcome(false, attempts, -1L, unavailable.getMessage());
            }
        }
        return new OptimisticAllocationOutcome(false, attempts, -1L, "Exhausted retries");
    }

    public record OptimisticAllocationOutcome(
            boolean allocated,
            int attempts,
            long resultingVersion,
            String message
    ) {
    }
}
