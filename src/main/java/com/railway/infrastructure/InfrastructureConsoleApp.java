package com.railway.infrastructure;

import com.railway.domain.enums.Gender;
import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.infrastructure.concurrency.BoundedAsyncExecutor;
import com.railway.infrastructure.concurrency.ConcurrencyPrimitivesShowcase;
import com.railway.infrastructure.concurrency.JavaMemoryModelShowcase;
import com.railway.infrastructure.database.DatabaseIsolationDemoService;
import com.railway.infrastructure.locking.ConcurrentBookingCoordinator;
import com.railway.infrastructure.locking.OptimisticSeatAllocatorService;
import com.railway.infrastructure.locking.PessimisticSeatAllocatorService;
import com.railway.infrastructure.monitoring.CorrelationContext;
import com.railway.infrastructure.monitoring.RailwayMetrics;
import com.railway.infrastructure.outbox.DurableOutboxService;
import com.railway.infrastructure.outbox.PersistentIdempotentEventConsumer;
import com.railway.infrastructure.persistence.dto.BookingSummaryDto;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.infrastructure.reporting.ReportExportImportService;
import com.railway.infrastructure.transaction.TransactionalBookingOrchestrator;
import com.railway.payment.outbox.OutboxEvent;
import com.railway.payment.outbox.OutboxEventType;
import com.railway.repository.BookingRepository;
import com.railway.repository.PassengerRepository;
import com.railway.repository.TrainRepository;
import com.railway.service.BookingRequest;
import com.railway.ui.console.InputReader;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Interactive Console Infrastructure Test Harness (Part 3).
 * Executes real database, concurrency, locking, JMM, isolation, outbox, reporting,
 * metrics, and load demonstrations against the configured database (PostgreSQL or H2 profile).
 */
public class InfrastructureConsoleApp {

    private final ConfigurableApplicationContext ctx;
    private final InputReader input;

    public InfrastructureConsoleApp(ConfigurableApplicationContext ctx, Scanner scanner) {
        this.ctx = ctx;
        this.input = new InputReader(scanner);
    }

    public static void main(String[] args) {
        SpringApplicationBuilder builder = new SpringApplicationBuilder(RailwayInfrastructureApplication.class)
                .web(WebApplicationType.NONE);
        try (ConfigurableApplicationContext ctx = builder.run(args);
             Scanner scanner = new Scanner(System.in)) {
            new InfrastructureConsoleApp(ctx, scanner).run();
        }
    }

    public void run() {
        CorrelationContext.init(null, null);
        try {
            boolean running = true;
            while (running) {
                printMenu();
                if (!input.hasMoreInput()) {
                    break;
                }
                int choice = input.readIntInRange("Select an option (1-14): ", 1, 14);
                System.out.println();
                try {
                    switch (choice) {
                        case 1 -> testDatabaseConnection();
                        case 2 -> viewAllBookings();
                        case 3 -> testConcurrentSeatBooking();
                        case 4 -> demonstrateOptimisticLocking();
                        case 5 -> demonstratePessimisticLocking();
                        case 6 -> demonstrateRaceConditionAndJmm();
                        case 7 -> testTransactionRollback();
                        case 8 -> demonstrateIsolationAnomalies();
                        case 9 -> testOutboxProcessing();
                        case 10 -> testDuplicateEventDelivery();
                        case 11 -> exportBookingReport();
                        case 12 -> viewSystemMetrics();
                        case 13 -> runLoadSimulation();
                        case 14 -> {
                            System.out.println("Exiting Railway Infrastructure Test Console. Goodbye!");
                            running = false;
                        }
                        default -> System.out.println("Invalid option.");
                    }
                } catch (Exception ex) {
                    System.out.println("[ERROR] " + ex.getMessage());
                }
                if (running && !input.hasMoreInput()) {
                    break;
                }
                if (running) {
                    System.out.println();
                }
            }
        } finally {
            CorrelationContext.clear();
        }
    }

    private void printMenu() {
        System.out.println("========================================");
        System.out.println(" RAILWAY INFRASTRUCTURE TEST CONSOLE");
        System.out.println("========================================");
        System.out.println("1. Test Database Connection");
        System.out.println("2. View All Bookings");
        System.out.println("3. Test Concurrent Seat Booking");
        System.out.println("4. Demonstrate Optimistic Locking");
        System.out.println("5. Demonstrate Pessimistic Locking");
        System.out.println("6. Demonstrate Race Condition");
        System.out.println("7. Test Transaction Rollback");
        System.out.println("8. Demonstrate Isolation Anomalies");
        System.out.println("9. Test Outbox Processing");
        System.out.println("10. Test Duplicate Event Delivery");
        System.out.println("11. Export Booking Report");
        System.out.println("12. View System Metrics");
        System.out.println("13. Run Load Simulation");
        System.out.println("14. Exit");
        System.out.println("========================================");
    }

    private void testDatabaseConnection() throws Exception {
        DataSource ds = ctx.getBean(DataSource.class);
        try (Connection conn = ds.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM trains")) {
            DatabaseMetaData meta = conn.getMetaData();
            rs.next();
            int trainCount = rs.getInt(1);
            System.out.println("[OK] Database Connected:");
            System.out.println("  Product : " + meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion());
            System.out.println("  URL     : " + meta.getURL());
            System.out.println("  Trains  : " + trainCount + " seeded train(s)");
        }
    }

    private void viewAllBookings() {
        TransactionalBookingOrchestrator orchestrator = ctx.getBean(TransactionalBookingOrchestrator.class);
        List<BookingSummaryDto> bookings = orchestrator.getAllBookingSummaries();
        if (bookings.isEmpty()) {
            System.out.println("No bookings stored yet.");
            return;
        }
        System.out.printf("%-14s %-12s %-8s %-10s %-12s %-10s %-10s%n",
                "BOOKING_ID", "PNR", "TRAIN", "CLASS", "DATE", "FARE(₹)", "STATUS");
        for (BookingSummaryDto b : bookings) {
            System.out.printf("%-14s %-12s %-8s %-10s %-12s %-10.2f %-10s%n",
                    b.bookingId(), b.pnr(), b.trainNumber(), b.travelClass().getCode(),
                    b.journeyDate(), b.totalFarePaise() / 100.0, b.status());
        }
    }

    private void testConcurrentSeatBooking() {
        ConcurrentBookingCoordinator coordinator = ctx.getBean(ConcurrentBookingCoordinator.class);
        LocalDate date = LocalDate.now().plusDays(14);
        var report = coordinator.simulateContentionOnSingleSeat("12952", TravelClass.FIRST_AC, date, 10);
        System.out.println("Concurrent Seat Booking Simulation:");
        System.out.println("  Train / Target Seat : " + report.trainNumber() + " / " + report.targetSeatCode());
        System.out.println("  Concurrent Threads  : " + report.concurrentThreads());
        System.out.println("  Succeeded           : " + report.successfulBookings());
        System.out.println("  Rejected Conflicts  : " + report.rejectedConflicts());
        System.out.println("  Active DB Rows      : " + report.activeAllocationsInDb());
        System.out.println("  Winning PNR(s)      : " + report.winningPnrs());
    }

    private void demonstrateOptimisticLocking() {
        SeatJpaRepository seatJpa = ctx.getBean(SeatJpaRepository.class);
        OptimisticSeatAllocatorService optService = ctx.getBean(OptimisticSeatAllocatorService.class);
        List<SeatEntity> available = seatJpa.findByTrainIdAndTravelClassAndStatusOrderByCoachNumberAscSeatNumberAsc(
                "TRN-12302", TravelClass.FIRST_AC, SeatStatus.AVAILABLE);
        if (available.isEmpty()) {
            System.out.println("No available seat in TRN-12302 1A for optimistic lock demo.");
            return;
        }
        String seatPk = available.getFirst().getSeatPk();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<OptimisticSeatAllocatorService.OptimisticAllocationOutcome> outcomes = new ArrayList<>();
        Thread t1 = new Thread(() -> {
            ready.countDown();
            awaitQuiet(start);
            synchronized (outcomes) {
                outcomes.add(optService.bookSeatWithRetry(seatPk));
            }
        });
        Thread t2 = new Thread(() -> {
            ready.countDown();
            awaitQuiet(start);
            synchronized (outcomes) {
                outcomes.add(optService.bookSeatWithRetry(seatPk));
            }
        });
        t1.start();
        t2.start();
        awaitQuiet(ready);
        start.countDown();
        joinQuiet(t1);
        joinQuiet(t2);
        System.out.println("Optimistic Locking (@Version) Outcomes for " + seatPk + ":");
        outcomes.forEach(o -> System.out.println("  " + o));
    }

    private void demonstratePessimisticLocking() {
        PessimisticSeatAllocatorService pessService = ctx.getBean(PessimisticSeatAllocatorService.class);
        SeatJpaRepository seatJpa = ctx.getBean(SeatJpaRepository.class);
        List<SeatEntity> available = seatJpa.findByTrainIdAndTravelClassAndStatusOrderByCoachNumberAscSeatNumberAsc(
                "TRN-12622", TravelClass.SECOND_AC, SeatStatus.AVAILABLE);
        if (available.isEmpty()) {
            System.out.println("No available seat in TRN-12622 2A for pessimistic lock demo.");
            return;
        }
        String seatPk = available.getFirst().getSeatPk();
        AtomicInteger wins = new AtomicInteger();
        AtomicInteger losses = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        Runnable worker = () -> {
            awaitQuiet(start);
            try {
                pessService.lockAndBookSpecificSeat(seatPk);
                wins.incrementAndGet();
            } catch (Exception ex) {
                losses.incrementAndGet();
            }
        };
        Thread t1 = new Thread(worker);
        Thread t2 = new Thread(worker);
        t1.start();
        t2.start();
        start.countDown();
        joinQuiet(t1);
        joinQuiet(t2);
        System.out.println("Pessimistic Locking (SELECT ... FOR UPDATE) for " + seatPk + ":");
        System.out.println("  Succeeded=" + wins.get() + ", Rejected=" + losses.get());
    }

    private void demonstrateRaceConditionAndJmm() {
        var showcase = new ConcurrencyPrimitivesShowcase();
        var race = showcase.demonstrateRaceConditionVsSafePrimitives(8, 2000);
        System.out.println("Concurrency Primitives & Race Condition Demo (expected=" + race.expectedTotal() + "):");
        System.out.println("  Unsafe int++      : " + race.unsafeObservedTotal());
        System.out.println("  AtomicInteger     : " + race.atomicIntegerTotal());
        System.out.println("  synchronized      : " + race.synchronizedTotal());
        System.out.println("  ReentrantLock     : " + race.reentrantLockTotal());
        System.out.println("  ConcurrentHashMap : " + race.concurrentHashMapTotal());

        var jmm = new JavaMemoryModelShowcase().demonstrateVisibilityAndAtomicity(6, 2000);
        System.out.println("Java Memory Model & Safe Publication Demo:");
        System.out.println("  volatile++ (non-atomic) : " + jmm.volatileNonAtomicObserved() + " / " + jmm.expectedIncrements());
        System.out.println("  AtomicInteger           : " + jmm.atomicObserved());
        System.out.println("  Happens-Before verified : " + jmm.happensBeforeVerified());
        System.out.println("  4 Safe Publications     : " + jmm.staticPublishedName() + ", "
                + jmm.volatilePublishedName() + ", FinalFields, " + jmm.synchronizedPublishedName());
    }

    private void testTransactionRollback() {
        TransactionalBookingOrchestrator orchestrator = ctx.getBean(TransactionalBookingOrchestrator.class);
        BookingRepository bookingRepo = ctx.getBean(BookingRepository.class);
        PassengerRepository passengerRepo = ctx.getBean(PassengerRepository.class);
        TrainRepository trainRepo = ctx.getBean(TrainRepository.class);

        Passenger p = passengerRepo.findAll().stream().findFirst().orElseThrow();
        Train t = trainRepo.findByTrainNumber("12639").orElseThrow();
        int bookingsBefore = bookingRepo.findAll().size();
        long availableBefore = t.countAvailableSeats(TravelClass.CHAIR_CAR);

        try {
            orchestrator.createBookingAndForceRollback(new BookingRequest(
                    "12639", TravelClass.CHAIR_CAR, 2, SeatPreference.any(), p, LocalDate.now().plusDays(10)));
        } catch (TransactionalBookingOrchestrator.SimulatedTransactionRollbackException expected) {
            System.out.println("Forced rollback exception caught: " + expected.getMessage());
        }

        int bookingsAfter = bookingRepo.findAll().size();
        long availableAfter = trainRepo.findByTrainNumber("12639").orElseThrow()
                .countAvailableSeats(TravelClass.CHAIR_CAR);
        System.out.println("Rollback Verification: bookingsBefore=" + bookingsBefore + ", bookingsAfter=" + bookingsAfter
                + ", seatsBefore=" + availableBefore + ", seatsAfter=" + availableAfter);
    }

    private void demonstrateIsolationAnomalies() {
        DatabaseIsolationDemoService iso = ctx.getBean(DatabaseIsolationDemoService.class);
        var report = iso.runFullAnomalySuite();
        System.out.println("Database Isolation & Anomalies Report:");
        System.out.println("  1. Dirty Read        : " + report.dirtyRead());
        System.out.println("  2. Non-Repeatable    : " + report.nonRepeatableRead());
        System.out.println("  3. Phantom Read      : " + report.phantomRead());
        System.out.println("  4. Lost Update       : " + report.lostUpdate());
        System.out.println("  5. Write Skew        : " + report.writeSkew());
    }

    private void testOutboxProcessing() {
        DurableOutboxService outbox = ctx.getBean(DurableOutboxService.class);
        var crashReport = outbox.demonstrateCrashRecovery("DEMO-AGG-" + System.currentTimeMillis());
        System.out.println("Outbox Crash Recovery Report:");
        System.out.println("  Total Committed       : " + crashReport.totalCommittedEvents());
        System.out.println("  Delivered Pre-Crash   : " + crashReport.deliveredBeforeCrash());
        System.out.println("  Recovered Post-Crash  : " + crashReport.recoveredAfterRestart());
        System.out.println("  Duplicates Ignored    : " + crashReport.duplicateDeliveriesIgnored());
    }

    private void testDuplicateEventDelivery() throws Exception {
        DurableOutboxService outbox = ctx.getBean(DurableOutboxService.class);
        PersistentIdempotentEventConsumer consumer = ctx.getBean(PersistentIdempotentEventConsumer.class);
        OutboxEvent evt = outbox.record(OutboxEventType.PAYMENT_SUCCEEDED, "DUP-TEST-1", "amount=150000");
        AtomicInteger sideEffects = new AtomicInteger();

        boolean first = consumer.acceptWithHandler(evt, e -> sideEffects.incrementAndGet());
        boolean second = consumer.acceptWithHandler(evt, e -> sideEffects.incrementAndGet());
        outbox.publishPending();

        System.out.println("Duplicate Event Delivery Guard:");
        System.out.println("  First delivery applied  : " + first);
        System.out.println("  Second delivery applied : " + second);
        System.out.println("  Actual side effects     : " + sideEffects.get() + " (must be 1)");
    }

    private void exportBookingReport() throws Exception {
        ReportExportImportService reporting = ctx.getBean(ReportExportImportService.class);
        Path dir = Path.of("target", "reports");
        Path bookingsCsv = reporting.exportBookingsCsv(dir.resolve("bookings.csv"));
        Path passengersCsv = reporting.exportPassengersCsv(dir.resolve("passengers.csv"));
        Path summaryJson = reporting.exportDailyRailwaySummaryJson(dir.resolve("daily-summary.json"), LocalDate.now());
        var imported = reporting.importBookingsCsv(bookingsCsv);
        System.out.println("Reports Exported:");
        System.out.println("  Bookings CSV   : " + bookingsCsv.toAbsolutePath() + " (imported rows=" + imported.validRows().size() + ")");
        System.out.println("  Passengers CSV : " + passengersCsv.toAbsolutePath());
        System.out.println("  Summary JSON   : " + summaryJson.toAbsolutePath());
    }

    private void viewSystemMetrics() {
        RailwayMetrics metrics = ctx.getBean(RailwayMetrics.class);
        var snap = metrics.snapshot();
        System.out.println("Micrometer & HikariCP Metrics Snapshot:");
        System.out.println("  Booking Successes/Failures : " + snap.bookingSuccessCount() + " / " + snap.bookingFailureCount()
                + String.format(" (rate=%.2f%%)", snap.bookingSuccessRate() * 100.0));
        System.out.println("  Seat Allocation Failures   : " + snap.seatAllocationFailureCount());
        System.out.println("  Payment Failures           : " + snap.paymentFailureCount()
                + String.format(" (rate=%.2f%%)", snap.paymentFailureRate() * 100.0));
        System.out.println("  Concurrent Conflicts       : " + snap.concurrentConflictCount());
        System.out.println("  Mean DB Tx Latency (ms)    : " + String.format("%.3f", snap.meanDbTransactionLatencyMs()));
        System.out.println("  HikariCP Active/Idle/Total : " + snap.activeDbConnections()
                + " / " + snap.idleDbConnections() + " / " + snap.totalDbConnections());
    }

    private void runLoadSimulation() {
        BoundedAsyncExecutor executor = ctx.getBean(BoundedAsyncExecutor.class);
        TrainRepository trainRepo = ctx.getBean(TrainRepository.class);
        TransactionalBookingOrchestrator orchestrator = ctx.getBean(TransactionalBookingOrchestrator.class);
        Passenger p = new Passenger(PassengerId.generate(), "Load Tester", 29, Gender.MALE, ContactNumber.of("9777777777"));

        int requests = 20;
        List<CompletableFuture<Boolean>> futures = new ArrayList<>();
        for (int i = 0; i < requests; i++) {
            final int idx = i;
            futures.add(executor.submitAsync(() -> {
                if (idx % 2 == 0) {
                    trainRepo.findByTrainNumber("12952");
                    return true;
                }
                orchestrator.getAllBookingSummaries();
                return p.getAge() > 0;
            }));
        }
        long ok = futures.stream().map(CompletableFuture::join).filter(Boolean::booleanValue).count();
        System.out.println("Bounded Load Simulation completed: " + ok + "/" + requests
                + " tasks succeeded, completedPoolTasks=" + executor.getCompletedTaskCount());
    }

    private void awaitQuiet(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void joinQuiet(Thread t) {
        try {
            t.join(5000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
