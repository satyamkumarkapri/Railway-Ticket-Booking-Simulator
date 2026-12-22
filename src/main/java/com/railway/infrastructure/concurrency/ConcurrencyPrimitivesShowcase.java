package com.railway.infrastructure.concurrency;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Demonstrates concurrency primitives and failure modes in isolation:
 * race conditions, {@code synchronized}, {@link ReentrantLock}, {@link AtomicInteger},
 * {@link ConcurrentHashMap}, and thread confinement.
 */
public class ConcurrencyPrimitivesShowcase {

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final AtomicInteger atomicCounter = new AtomicInteger(0);

    @MutableStateClassification(value = MutableStateClassification.StateCategory.GUARDED_BY_LOCK, guard = "this monitor")
    private int synchronizedCounter = 0;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final ReentrantLock reentrantLock = new ReentrantLock();

    @MutableStateClassification(value = MutableStateClassification.StateCategory.GUARDED_BY_LOCK, guard = "reentrantLock")
    private int lockCounter = 0;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final ConcurrentHashMap<String, Integer> concurrentSeatHistogram = new ConcurrentHashMap<>();

    @MutableStateClassification(value = MutableStateClassification.StateCategory.THREAD_CONFINED, guard = "ThreadLocal")
    private final ThreadLocal<Integer> threadConfinedCounter = ThreadLocal.withInitial(() -> 0);

    public RaceConditionResult demonstrateRaceConditionVsSafePrimitives(int threads, int incrementsPerThread) {
        int expected = threads * incrementsPerThread;
        int[] unsafeCounter = new int[]{0};
        atomicCounter.set(0);
        synchronizedCounter = 0;
        lockCounter = 0;
        concurrentSeatHistogram.clear();

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int t = 0; t < threads; t++) {
                final int workerId = t;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    try {
                        for (int i = 0; i < incrementsPerThread; i++) {
                            // Deliberately unsafe non-atomic read-modify-write for demonstration ONLY
                            int snapshot = unsafeCounter[0];
                            if ((i & 31) == 0) {
                                Thread.yield();
                            }
                            unsafeCounter[0] = snapshot + 1;

                            atomicCounter.incrementAndGet();
                            incrementSynchronized();
                            incrementWithReentrantLock();
                            concurrentSeatHistogram.merge("WORKER-" + (workerId % 3), 1, Integer::sum);
                            threadConfinedCounter.set(threadConfinedCounter.get() + 1);
                        }
                    } finally {
                        threadConfinedCounter.remove();
                    }
                }));
            }
            ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        } catch (Exception e) {
            throw new IllegalStateException("Concurrency demonstration failed", e);
        } finally {
            pool.shutdown();
        }

        int mapTotal = concurrentSeatHistogram.values().stream().mapToInt(Integer::intValue).sum();
        return new RaceConditionResult(
                expected,
                unsafeCounter[0],
                atomicCounter.get(),
                synchronizedCounter,
                lockCounter,
                mapTotal,
                Map.copyOf(concurrentSeatHistogram)
        );
    }

    private synchronized void incrementSynchronized() {
        synchronizedCounter++;
    }

    private void incrementWithReentrantLock() {
        reentrantLock.lock();
        try {
            lockCounter++;
        } finally {
            reentrantLock.unlock();
        }
    }

    public record RaceConditionResult(
            int expectedTotal,
            int unsafeObservedTotal,
            int atomicIntegerTotal,
            int synchronizedTotal,
            int reentrantLockTotal,
            int concurrentHashMapTotal,
            Map<String, Integer> perBucketCounts
    ) {
    }
}
