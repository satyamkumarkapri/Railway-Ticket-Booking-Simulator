package com.railway.infrastructure.monitoring;

import com.railway.infrastructure.concurrency.MutableStateClassification;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Central Micrometer observability registry exposing all 8 operational metrics:
 * booking success rate, seat allocation failure rate, payment failure rate,
 * booking latency, DB transaction latency, outbox processing delay,
 * HikariCP pool usage, and concurrent booking conflicts.
 */
@Component
public class RailwayMetrics {

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final Counter bookingSuccessCounter;

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final Counter bookingFailureCounter;

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final Counter seatAllocationFailureCounter;

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final Counter paymentSuccessCounter;

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final Counter paymentFailureCounter;

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final Counter concurrentConflictCounter;

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final Timer bookingLatencyTimer;

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final Timer dbTransactionLatencyTimer;

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final Timer outboxDelayTimer;

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final AtomicLong bookingAttempts = new AtomicLong(0);

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final AtomicLong bookingSuccesses = new AtomicLong(0);

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final AtomicLong paymentAttempts = new AtomicLong(0);

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final AtomicLong paymentFailures = new AtomicLong(0);

    @MutableStateClassification(MutableStateClassification.StateCategory.IMMUTABLE)
    private final DataSource dataSource;

    public RailwayMetrics(MeterRegistry registry, DataSource dataSource) {
        this.dataSource = dataSource;
        this.bookingSuccessCounter = Counter.builder("railway.booking.success").register(registry);
        this.bookingFailureCounter = Counter.builder("railway.booking.failure").register(registry);
        this.seatAllocationFailureCounter = Counter.builder("railway.seat.allocation.failures").register(registry);
        this.paymentSuccessCounter = Counter.builder("railway.payment.success").register(registry);
        this.paymentFailureCounter = Counter.builder("railway.payment.failure").register(registry);
        this.concurrentConflictCounter = Counter.builder("railway.booking.concurrent.conflicts").register(registry);

        this.bookingLatencyTimer = Timer.builder("railway.booking.latency").register(registry);
        this.dbTransactionLatencyTimer = Timer.builder("railway.db.transaction.latency").register(registry);
        this.outboxDelayTimer = Timer.builder("railway.outbox.processing.delay").register(registry);

        Gauge.builder("railway.booking.success.rate", bookingSuccesses,
                        s -> {
                            long total = bookingAttempts.get();
                            return total == 0 ? 1.0 : (double) s.get() / total;
                        })
                .register(registry);
        Gauge.builder("railway.payment.failure.rate", paymentFailures,
                        f -> {
                            long total = paymentAttempts.get();
                            return total == 0 ? 0.0 : (double) f.get() / total;
                        })
                .register(registry);
        Gauge.builder("railway.db.pool.active", dataSource, ds -> poolBeanOf(ds) != null ? poolBeanOf(ds).getActiveConnections() : 0)
                .register(registry);
        Gauge.builder("railway.db.pool.idle", dataSource, ds -> poolBeanOf(ds) != null ? poolBeanOf(ds).getIdleConnections() : 0)
                .register(registry);
        Gauge.builder("railway.db.pool.total", dataSource, ds -> poolBeanOf(ds) != null ? poolBeanOf(ds).getTotalConnections() : 0)
                .register(registry);
    }

    private static HikariPoolMXBean poolBeanOf(DataSource ds) {
        if (ds instanceof HikariDataSource hikari) {
            return hikari.getHikariPoolMXBean();
        }
        return null;
    }

    public void recordBookingSuccess() {
        bookingAttempts.incrementAndGet();
        bookingSuccesses.incrementAndGet();
        bookingSuccessCounter.increment();
    }

    public void recordBookingFailure() {
        bookingAttempts.incrementAndGet();
        bookingFailureCounter.increment();
    }

    public void recordSeatAllocationFailure() {
        seatAllocationFailureCounter.increment();
    }

    public void recordPaymentSuccess() {
        paymentAttempts.incrementAndGet();
        paymentSuccessCounter.increment();
    }

    public void recordPaymentFailure() {
        paymentAttempts.incrementAndGet();
        paymentFailures.incrementAndGet();
        paymentFailureCounter.increment();
    }

    public void recordConcurrentConflict() {
        concurrentConflictCounter.increment();
    }

    public void recordBookingLatencyNanos(long nanos) {
        bookingLatencyTimer.record(Math.max(0L, nanos), TimeUnit.NANOSECONDS);
    }

    public void recordDbTransactionLatencyNanos(long nanos) {
        dbTransactionLatencyTimer.record(Math.max(0L, nanos), TimeUnit.NANOSECONDS);
    }

    public void recordOutboxDelay(Duration delay) {
        if (delay != null && !delay.isNegative()) {
            outboxDelayTimer.record(delay);
        }
    }

    public double getBookingSuccessRate() {
        long total = bookingAttempts.get();
        return total == 0 ? 1.0 : (double) bookingSuccesses.get() / total;
    }

    public double getPaymentFailureRate() {
        long total = paymentAttempts.get();
        return total == 0 ? 0.0 : (double) paymentFailures.get() / total;
    }

    public int getActiveDbConnections() {
        HikariPoolMXBean bean = getPoolBean();
        return bean != null ? bean.getActiveConnections() : 0;
    }

    public int getIdleDbConnections() {
        HikariPoolMXBean bean = getPoolBean();
        return bean != null ? bean.getIdleConnections() : 0;
    }

    public int getTotalDbConnections() {
        HikariPoolMXBean bean = getPoolBean();
        return bean != null ? bean.getTotalConnections() : 0;
    }

    private HikariPoolMXBean getPoolBean() {
        if (dataSource instanceof HikariDataSource hikari) {
            return hikari.getHikariPoolMXBean();
        }
        return null;
    }

    public MetricsSnapshot snapshot() {
        return new MetricsSnapshot(
                bookingSuccessCounter.count(),
                bookingFailureCounter.count(),
                getBookingSuccessRate(),
                seatAllocationFailureCounter.count(),
                paymentSuccessCounter.count(),
                paymentFailureCounter.count(),
                getPaymentFailureRate(),
                concurrentConflictCounter.count(),
                bookingLatencyTimer.mean(TimeUnit.MILLISECONDS),
                dbTransactionLatencyTimer.mean(TimeUnit.MILLISECONDS),
                outboxDelayTimer.mean(TimeUnit.MILLISECONDS),
                getActiveDbConnections(),
                getIdleDbConnections(),
                getTotalDbConnections()
        );
    }

    public record MetricsSnapshot(
            double bookingSuccessCount,
            double bookingFailureCount,
            double bookingSuccessRate,
            double seatAllocationFailureCount,
            double paymentSuccessCount,
            double paymentFailureCount,
            double paymentFailureRate,
            double concurrentConflictCount,
            double meanBookingLatencyMs,
            double meanDbTransactionLatencyMs,
            double meanOutboxDelayMs,
            int activeDbConnections,
            int idleDbConnections,
            int totalDbConnections
    ) {
    }
}
