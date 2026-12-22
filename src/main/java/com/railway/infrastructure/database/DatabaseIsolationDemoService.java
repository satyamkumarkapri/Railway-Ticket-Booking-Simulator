package com.railway.infrastructure.database;

import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Real two-connection JDBC demonstration of database isolation levels and anomalies:
 * <ol>
 *     <li>Dirty Read (PostgreSQL treats READ UNCOMMITTED as READ COMMITTED; no dirty reads)</li>
 *     <li>Non-Repeatable Read (observed under READ COMMITTED; prevented under REPEATABLE READ)</li>
 *     <li>Phantom Read (observed under READ COMMITTED; prevented under PostgreSQL REPEATABLE READ MVCC)</li>
 *     <li>Lost Update (observed with naive read-modify-write under READ COMMITTED; prevented via optimistic version or FOR UPDATE)</li>
 *     <li>Write Skew (possible under REPEATABLE READ snapshot isolation across two distinct rows; prevented via SERIALIZABLE or parent row FOR UPDATE)</li>
 * </ol>
 */
@Service
public class DatabaseIsolationDemoService {

    private final DataSource dataSource;

    public DatabaseIsolationDemoService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public IsolationSuiteReport runFullAnomalySuite() {
        ensureDemoTables();
        DirtyReadReport dirtyRead = demonstrateDirtyRead();
        NonRepeatableReadReport nonRepeatable = demonstrateNonRepeatableRead();
        PhantomReadReport phantom = demonstratePhantomRead();
        LostUpdateReport lostUpdate = demonstrateLostUpdateAndFix();
        WriteSkewReport writeSkew = demonstrateWriteSkewAndFix();
        return new IsolationSuiteReport(dirtyRead, nonRepeatable, phantom, lostUpdate, writeSkew);
    }

    public DirtyReadReport demonstrateDirtyRead() {
        ensureDemoTables();
        resetFareRow("DEMO-DR", 100000L);
        try (Connection tx1 = dataSource.getConnection();
             Connection tx2 = dataSource.getConnection()) {
            tx1.setAutoCommit(false);
            tx2.setAutoCommit(false);
            tx1.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            tx2.setTransactionIsolation(Connection.TRANSACTION_READ_UNCOMMITTED);

            try (PreparedStatement upd = tx1.prepareStatement(
                    "UPDATE isolation_demo_fares SET fare_paise = 250000 WHERE code = 'DEMO-DR'")) {
                upd.executeUpdate();
            }

            long tx2ReadBeforeRollback = readFare(tx2, "DEMO-DR");
            tx1.rollback();
            tx2.commit();

            return new DirtyReadReport(
                    tx2ReadBeforeRollback,
                    tx2ReadBeforeRollback == 250000L,
                    "PostgreSQL maps READ UNCOMMITTED -> READ COMMITTED, so uncommitted writes are never visible."
            );
        } catch (SQLException ex) {
            throw new IllegalStateException("Dirty read demo failed", ex);
        }
    }

    public NonRepeatableReadReport demonstrateNonRepeatableRead() {
        ensureDemoTables();
        long rcFirst = readTwiceUnderUpdate(Connection.TRANSACTION_READ_COMMITTED, "DEMO-NR-RC");
        long rcSecond = lastSecondRead;
        long rrFirst = readTwiceUnderUpdate(Connection.TRANSACTION_REPEATABLE_READ, "DEMO-NR-RR");
        long rrSecond = lastSecondRead;
        return new NonRepeatableReadReport(
                rcFirst, rcSecond, rcFirst != rcSecond,
                rrFirst, rrSecond, rrFirst == rrSecond
        );
    }

    private volatile long lastSecondRead;

    private long readTwiceUnderUpdate(int isolationLevel, String key) {
        resetFareRow(key, 100000L);
        try (Connection tx1 = dataSource.getConnection();
             Connection tx2 = dataSource.getConnection()) {
            tx1.setAutoCommit(false);
            tx2.setAutoCommit(false);
            tx1.setTransactionIsolation(isolationLevel);
            tx2.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);

            long firstRead = readFare(tx1, key);

            try (PreparedStatement upd = tx2.prepareStatement(
                    "UPDATE isolation_demo_fares SET fare_paise = 175000 WHERE code = ?")) {
                upd.setString(1, key);
                upd.executeUpdate();
            }
            tx2.commit();

            lastSecondRead = readFare(tx1, key);
            tx1.commit();
            return firstRead;
        } catch (SQLException ex) {
            throw new IllegalStateException("Non-repeatable read demo failed", ex);
        }
    }

    public PhantomReadReport demonstratePhantomRead() {
        ensureDemoTables();
        int[] rcCounts = countTwiceWithConcurrentInsert(Connection.TRANSACTION_READ_COMMITTED, "PH-RC");
        int[] rrCounts = countTwiceWithConcurrentInsert(Connection.TRANSACTION_REPEATABLE_READ, "PH-RR");
        return new PhantomReadReport(
                rcCounts[0], rcCounts[1], rcCounts[1] > rcCounts[0],
                rrCounts[0], rrCounts[1], rrCounts[0] == rrCounts[1]
        );
    }

    private int[] countTwiceWithConcurrentInsert(int isolationLevel, String tag) {
        try (Connection setup = dataSource.getConnection()) {
            try (PreparedStatement del = setup.prepareStatement(
                    "DELETE FROM isolation_demo_quotas WHERE group_tag = ?")) {
                del.setString(1, tag);
                del.executeUpdate();
            }
            insertQuotaRow(setup, tag + "-1", tag, true);
        } catch (SQLException ex) {
            throw new IllegalStateException("Setup phantom demo failed", ex);
        }

        try (Connection tx1 = dataSource.getConnection();
             Connection tx2 = dataSource.getConnection()) {
            tx1.setAutoCommit(false);
            tx2.setAutoCommit(false);
            tx1.setTransactionIsolation(isolationLevel);
            tx2.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);

            int first = countActiveQuotas(tx1, tag);
            insertQuotaRow(tx2, tag + "-2", tag, true);
            tx2.commit();
            int second = countActiveQuotas(tx1, tag);
            tx1.commit();
            return new int[]{first, second};
        } catch (SQLException ex) {
            throw new IllegalStateException("Phantom read demo failed", ex);
        }
    }

    public LostUpdateReport demonstrateLostUpdateAndFix() {
        ensureDemoTables();
        // 1. Naive read-modify-write under READ COMMITTED loses one increment
        resetFareRow("DEMO-LU", 100L);
        try (Connection tx1 = dataSource.getConnection();
             Connection tx2 = dataSource.getConnection()) {
            tx1.setAutoCommit(false);
            tx2.setAutoCommit(false);
            tx1.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            tx2.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);

            long v1 = readFare(tx1, "DEMO-LU");
            long v2 = readFare(tx2, "DEMO-LU");

            updateFare(tx1, "DEMO-LU", v1 + 50);
            tx1.commit();

            updateFare(tx2, "DEMO-LU", v2 + 50);
            tx2.commit();
        } catch (SQLException ex) {
            throw new IllegalStateException("Lost update demo failed", ex);
        }

        long naiveFinal = readFareOnce("DEMO-LU");

        // 2. Fix without SERIALIZABLE: Pessimistic row lock (SELECT ... FOR UPDATE) under READ COMMITTED
        resetFareRow("DEMO-LU-FIX", 100L);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<?> f1 = pool.submit(() -> lockedIncrement("DEMO-LU-FIX", 50L, ready, go));
            Future<?> f2 = pool.submit(() -> lockedIncrement("DEMO-LU-FIX", 50L, ready, go));
            ready.await(5, TimeUnit.SECONDS);
            go.countDown();
            f1.get();
            f2.get();
        } catch (Exception ex) {
            throw new IllegalStateException("Fixed lost update demo failed", ex);
        } finally {
            pool.shutdown();
        }
        long fixedFinal = readFareOnce("DEMO-LU-FIX");
        return new LostUpdateReport(200L, naiveFinal, fixedFinal, naiveFinal < 200L && fixedFinal == 200L);
    }

    /**
     * Write skew: two concurrent transactions each check that at least 1 seat/quota remains active across
     * two rows (row A and row B). Under REPEATABLE READ snapshot isolation, TX1 deactivates A while TX2
     * deactivates B; both see 2 active rows in their snapshot and both commit -> 0 active rows remain!
     * Fixed via parent row FOR UPDATE lock without making every transaction SERIALIZABLE.
     */
    public WriteSkewReport demonstrateWriteSkewAndFix() {
        ensureDemoTables();
        int remainingUnderRepeatableRead = runWriteSkewScenario("WS-RR", false);
        int remainingWithParentLock = runWriteSkewScenario("WS-LOCK", true);
        return new WriteSkewReport(
                remainingUnderRepeatableRead,
                remainingWithParentLock,
                remainingUnderRepeatableRead == 0,
                remainingWithParentLock == 1
        );
    }

    private int runWriteSkewScenario(String tag, boolean lockParentRow) {
        resetFareRow(tag + "-PARENT", 1L);
        try (Connection setup = dataSource.getConnection()) {
            try (PreparedStatement del = setup.prepareStatement(
                    "DELETE FROM isolation_demo_quotas WHERE group_tag = ?")) {
                del.setString(1, tag);
                del.executeUpdate();
            }
            insertQuotaRow(setup, tag + "-A", tag, true);
            insertQuotaRow(setup, tag + "-B", tag, true);
        } catch (SQLException ex) {
            throw new IllegalStateException("Setup write skew failed", ex);
        }

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch bothRead = new CountDownLatch(2);
        AtomicInteger committed = new AtomicInteger();

        try {
            Future<?> f1 = pool.submit(() -> executeWriteSkewTx(tag, tag + "-A", lockParentRow, bothRead, committed));
            Future<?> f2 = pool.submit(() -> executeWriteSkewTx(tag, tag + "-B", lockParentRow, bothRead, committed));
            f1.get();
            f2.get();
        } catch (Exception ex) {
            throw new IllegalStateException("Write skew execution failed", ex);
        } finally {
            pool.shutdown();
        }

        try (Connection verify = dataSource.getConnection()) {
            return countActiveQuotas(verify, tag);
        } catch (SQLException ex) {
            throw new IllegalStateException("Verify write skew failed", ex);
        }
    }

    private void executeWriteSkewTx(String tag,
                                    String rowToDeactivate,
                                    boolean lockParentRow,
                                    CountDownLatch barrier,
                                    AtomicInteger committed) {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            conn.setTransactionIsolation(lockParentRow
                    ? Connection.TRANSACTION_READ_COMMITTED
                    : Connection.TRANSACTION_REPEATABLE_READ);

            if (lockParentRow) {
                try (PreparedStatement lock = conn.prepareStatement(
                        "SELECT fare_paise FROM isolation_demo_fares WHERE code = ? FOR UPDATE")) {
                    lock.setString(1, tag + "-PARENT");
                    lock.executeQuery().close();
                }
            }

            int active = countActiveQuotas(conn, tag);
            if (!lockParentRow) {
                // Force both REPEATABLE READ transactions to take their snapshot before either updates
                barrier.countDown();
                barrier.await(5, TimeUnit.SECONDS);
            }

            if (active >= 2) {
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE isolation_demo_quotas SET is_active = FALSE WHERE slot_id = ?")) {
                    upd.setString(1, rowToDeactivate);
                    upd.executeUpdate();
                }
                conn.commit();
                committed.incrementAndGet();
            } else {
                conn.rollback();
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Write skew worker failed", ex);
        }
    }

    private void lockedIncrement(String code, long delta, CountDownLatch ready, CountDownLatch go) {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            long current;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT fare_paise FROM isolation_demo_fares WHERE code = ? FOR UPDATE")) {
                sel.setString(1, code);
                try (ResultSet rs = sel.executeQuery()) {
                    rs.next();
                    current = rs.getLong(1);
                }
            }
            updateFare(conn, code, current + delta);
            conn.commit();
        } catch (Exception ex) {
            throw new IllegalStateException("Locked increment failed", ex);
        }
    }

    private void ensureDemoTables() {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS isolation_demo_fares (
                        code VARCHAR(40) PRIMARY KEY,
                        fare_paise BIGINT NOT NULL
                    )
                    """);
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS isolation_demo_quotas (
                        slot_id VARCHAR(60) PRIMARY KEY,
                        group_tag VARCHAR(40) NOT NULL,
                        is_active BOOLEAN NOT NULL
                    )
                    """);
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed creating isolation demo tables", ex);
        }
    }

    private void resetFareRow(String code, long amount) {
        try (Connection conn = dataSource.getConnection()) {
            try (PreparedStatement del = conn.prepareStatement("DELETE FROM isolation_demo_fares WHERE code = ?")) {
                del.setString(1, code);
                del.executeUpdate();
            }
            try (PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO isolation_demo_fares (code, fare_paise) VALUES (?, ?)")) {
                ins.setString(1, code);
                ins.setLong(2, amount);
                ins.executeUpdate();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed resetting demo fare row", ex);
        }
    }

    private void insertQuotaRow(Connection conn, String slotId, String tag, boolean active) throws SQLException {
        try (PreparedStatement ins = conn.prepareStatement(
                "INSERT INTO isolation_demo_quotas (slot_id, group_tag, is_active) VALUES (?, ?, ?)")) {
            ins.setString(1, slotId);
            ins.setString(2, tag);
            ins.setBoolean(3, active);
            ins.executeUpdate();
        }
    }

    private int countActiveQuotas(Connection conn, String tag) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM isolation_demo_quotas WHERE group_tag = ? AND is_active = TRUE")) {
            ps.setString(1, tag);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private long readFareOnce(String code) {
        try (Connection conn = dataSource.getConnection()) {
            return readFare(conn, code);
        } catch (SQLException ex) {
            throw new IllegalStateException("Read fare failed", ex);
        }
    }

    private long readFare(Connection conn, String code) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT fare_paise FROM isolation_demo_fares WHERE code = ?")) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private void updateFare(Connection conn, String code, long newValue) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE isolation_demo_fares SET fare_paise = ? WHERE code = ?")) {
            ps.setLong(1, newValue);
            ps.setString(2, code);
            ps.executeUpdate();
        }
    }

    public record DirtyReadReport(long readValue, boolean dirtyReadOccurred, String explanation) {}

    public record NonRepeatableReadReport(
            long readCommittedFirst, long readCommittedSecond, boolean nonRepeatableOccurredInReadCommitted,
            long repeatableReadFirst, long repeatableReadSecond, boolean consistentInRepeatableRead
    ) {}

    public record PhantomReadReport(
            int readCommittedCount1, int readCommittedCount2, boolean phantomOccurredInReadCommitted,
            int repeatableReadCount1, int repeatableReadCount2, boolean preventedInRepeatableRead
    ) {}

    public record LostUpdateReport(
            long expectedTotal, long naiveReadCommittedResult, long pessimisticLockedResult, boolean fixedByLocking
    ) {}

    public record WriteSkewReport(
            int activeRemainingUnderRepeatableRead,
            int activeRemainingWithParentLock,
            boolean writeSkewOccurredUnderSnapshot,
            boolean preventedWithoutSerializable
    ) {}

    public record IsolationSuiteReport(
            DirtyReadReport dirtyRead,
            NonRepeatableReadReport nonRepeatableRead,
            PhantomReadReport phantomRead,
            LostUpdateReport lostUpdate,
            WriteSkewReport writeSkew
    ) {}
}
