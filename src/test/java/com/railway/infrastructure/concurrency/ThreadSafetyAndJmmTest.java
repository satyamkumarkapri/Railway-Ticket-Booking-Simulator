package com.railway.infrastructure.concurrency;

import com.railway.infrastructure.monitoring.RailwayMetrics;
import com.railway.infrastructure.outbox.DurableOutboxService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class ThreadSafetyAndJmmTest {

    @Test
    void raceConditionShowcaseProvesSafePrimitivesAreExact() {
        ConcurrencyPrimitivesShowcase showcase = new ConcurrencyPrimitivesShowcase();
        var result = showcase.demonstrateRaceConditionVsSafePrimitives(8, 3000);

        assertEquals(24_000, result.expectedTotal());
        assertEquals(24_000, result.atomicIntegerTotal());
        assertEquals(24_000, result.synchronizedTotal());
        assertEquals(24_000, result.reentrantLockTotal());
        assertEquals(24_000, result.concurrentHashMapTotal());
    }

    @Test
    void javaMemoryModelSafePublicationAndHappensBeforeWork() {
        JavaMemoryModelShowcase jmm = new JavaMemoryModelShowcase();
        var report = jmm.demonstrateVisibilityAndAtomicity(6, 2500);

        assertEquals(15_000, report.expectedIncrements());
        assertEquals(15_000, report.atomicObserved());
        assertTrue(report.happensBeforeVerified());
        assertEquals("RAILWAY-PROD-CONFIG", report.staticPublishedName());
        assertEquals("VOLATILE-PUB", report.volatilePublishedName());
        assertEquals("SYNC-PUB", report.synchronizedPublishedName());
        assertTrue(report.threadConfinedOutput().startsWith("JMM-SAFE@"));
    }

    @Test
    void boundedAsyncExecutorPropagatesResultsAndExceptionsGracefully() {
        BoundedAsyncExecutor executor = new BoundedAsyncExecutor(2, 4, 16, 10);
        try {
            List<CompletableFuture<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                final int val = i;
                futures.add(executor.submitAsync(() -> val * 2));
            }
            int sum = futures.stream().mapToInt(CompletableFuture::join).sum();
            assertEquals(90, sum);

            CompletableFuture<String> failing = executor.submitAsync(() -> {
                throw new IllegalStateException("Expected async error");
            });
            assertThrows(Exception.class, failing::join);
        } finally {
            executor.shutdownGracefully();
        }
    }

    @Test
    void allSharedFieldsInConcurrentInfrastructureClassesAreClassified() {
        List<Class<?>> classesToAudit = List.of(
                ConcurrencyPrimitivesShowcase.class,
                JavaMemoryModelShowcase.VolatilePublicationHolder.class,
                JavaMemoryModelShowcase.SynchronizedPublicationHolder.class,
                BoundedAsyncExecutor.class,
                BackgroundAuditAndNotificationWorker.class,
                DurableOutboxService.class,
                RailwayMetrics.class
        );

        for (Class<?> clazz : classesToAudit) {
            for (Field field : clazz.getDeclaredFields()) {
                if (field.isSynthetic() || Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                boolean isFinal = Modifier.isFinal(field.getModifiers());
                boolean annotated = field.isAnnotationPresent(MutableStateClassification.class);
                assertTrue(annotated || isFinal,
                        () -> "Unclassified mutable field detected: " + clazz.getName() + "#" + field.getName());
            }
        }
    }
}
