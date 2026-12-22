package com.railway.infrastructure.concurrency;

import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Demonstrates Java Memory Model (JMM) concepts:
 * <ul>
 *     <li>Happens-before guarantees ({@code volatile}, monitor lock, thread join)</li>
 *     <li>Atomicity vs visibility ({@code volatile} increment loses updates vs {@link AtomicInteger})</li>
 *     <li>Thread confinement via {@link ThreadLocal}</li>
 *     <li>All four Safe Publication idioms:
 *         <ol>
 *             <li>Static initialization</li>
 *             <li>Volatile reference</li>
 *             <li>Final fields after proper construction</li>
 *             <li>Synchronization</li>
 *         </ol>
 *     </li>
 * </ul>
 */
public class JavaMemoryModelShowcase {

    /**
     * 1. Safe Publication via Static Initializer (JVM class initialization lock guarantees happens-before).
     */
    public static final class StaticInitializedRegistry {
        private static final PublishedConfig INSTANCE = new PublishedConfig("RAILWAY-PROD-CONFIG", 20);

        private StaticInitializedRegistry() {
        }

        public static PublishedConfig getInstance() {
            return INSTANCE;
        }
    }

    /**
     * 3. Safe Publication via Immutable Final Fields (JMM final-field freeze guarantee upon constructor completion).
     */
    public static final class PublishedConfig {
        private final String name;
        private final int maxPoolSize;

        public PublishedConfig(String name, int maxPoolSize) {
            this.name = name;
            this.maxPoolSize = maxPoolSize;
        }

        public String getName() { return name; }
        public int getMaxPoolSize() { return maxPoolSize; }
    }

    /**
     * 2. Safe Publication via volatile reference.
     */
    public static final class VolatilePublicationHolder {
        @MutableStateClassification(value = MutableStateClassification.StateCategory.GUARDED_BY_LOCK, guard = "volatile write-read happens-before")
        private volatile PublishedConfig config;

        public void publish(PublishedConfig config) {
            this.config = config;
        }

        public PublishedConfig read() {
            return this.config;
        }
    }

    /**
     * 4. Safe Publication via Synchronization (monitor unlock happens-before subsequent lock).
     */
    public static final class SynchronizedPublicationHolder {
        @MutableStateClassification(value = MutableStateClassification.StateCategory.GUARDED_BY_LOCK, guard = "this monitor")
        private PublishedConfig config;

        public synchronized void publish(PublishedConfig config) {
            this.config = config;
        }

        public synchronized PublishedConfig read() {
            return this.config;
        }
    }

    /**
     * Demonstrates visibility + happens-before via volatile flag vs atomicity loss on volatile++.
     */
    public JmmReport demonstrateVisibilityAndAtomicity(int threads, int incrementsPerThread) {
        VolatileHolder volatileHolder = new VolatileHolder();
        AtomicInteger atomicTotal = new AtomicInteger(0);
        CountDownLatch start = new CountDownLatch(1);
        Thread[] workers = new Thread[threads];

        for (int i = 0; i < threads; i++) {
            workers[i] = new Thread(() -> {
                try {
                    start.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                for (int j = 0; j < incrementsPerThread; j++) {
                    // volatile guarantees visibility, NOT compound read-modify-write atomicity
                    volatileHolder.nonAtomicCounter++;
                    atomicTotal.incrementAndGet();
                }
            }, "jmm-worker-" + i);
            workers[i].start();
        }
        start.countDown();
        for (Thread worker : workers) {
            try {
                worker.join(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        // Thread happens-before via volatile signal
        AtomicBoolean observedHappensBefore = new AtomicBoolean(false);
        VolatileSignal signal = new VolatileSignal();
        Thread reader = new Thread(() -> {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (!signal.ready && System.nanoTime() < deadline) {
                Thread.onSpinWait();
            }
            if (signal.ready && signal.payloadValue == 42) {
                observedHappensBefore.set(true);
            }
        });
        reader.start();
        signal.payloadValue = 42; // non-volatile write BEFORE volatile write
        signal.ready = true;      // volatile write happens-before volatile read in reader
        try {
            reader.join(3000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // Safe publication checks
        PublishedConfig staticPub = StaticInitializedRegistry.getInstance();
        VolatilePublicationHolder volPub = new VolatilePublicationHolder();
        volPub.publish(new PublishedConfig("VOLATILE-PUB", 16));
        SynchronizedPublicationHolder syncPub = new SynchronizedPublicationHolder();
        syncPub.publish(new PublishedConfig("SYNC-PUB", 32));

        // Thread-confined formatting buffer (never shared across threads)
        ThreadLocal<StringBuilder> confinedBuffer = ThreadLocal.withInitial(StringBuilder::new);
        String confinedSnapshot;
        try {
            StringBuilder sb = confinedBuffer.get();
            sb.append("JMM-SAFE@").append(Instant.now());
            confinedSnapshot = sb.toString();
        } finally {
            confinedBuffer.remove();
        }

        return new JmmReport(
                threads * incrementsPerThread,
                volatileHolder.nonAtomicCounter,
                atomicTotal.get(),
                observedHappensBefore.get(),
                staticPub.getName(),
                volPub.read().getName(),
                syncPub.read().getName(),
                confinedSnapshot
        );
    }

    private static final class VolatileHolder {
        volatile int nonAtomicCounter = 0;
    }

    private static final class VolatileSignal {
        int payloadValue = 0;
        volatile boolean ready = false;
    }

    public record JmmReport(
            int expectedIncrements,
            int volatileNonAtomicObserved,
            int atomicObserved,
            boolean happensBeforeVerified,
            String staticPublishedName,
            String volatilePublishedName,
            String synchronizedPublishedName,
            String threadConfinedOutput
    ) {
    }
}
