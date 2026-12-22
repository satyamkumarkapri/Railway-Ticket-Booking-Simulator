package com.railway.infrastructure.concurrency;

import com.railway.validation.Contract;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Controlled bounded asynchronous executor for background tasks (notifications,
 * report generation, non-critical audit processing).
 * <p>
 * Enforces:
 * <ul>
 *     <li>Bounded {@link LinkedBlockingQueue} capacity</li>
 *     <li>Bounded thread pool limits ({@code corePoolSize}..{@code maxPoolSize})</li>
 *     <li>{@link ThreadPoolExecutor.CallerRunsPolicy} back-pressure when saturated</li>
 *     <li>Graceful shutdown via {@link PreDestroy}</li>
 * </ul>
 */
@Component
public class BoundedAsyncExecutor {

    private static final Logger log = LoggerFactory.getLogger(BoundedAsyncExecutor.class);

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final ThreadPoolExecutor executor;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final BlockingQueue<Runnable> workQueue;

    public BoundedAsyncExecutor(
            @Value("${railway.infrastructure.async.core-pool-size:4}") int corePoolSize,
            @Value("${railway.infrastructure.async.max-pool-size:8}") int maxPoolSize,
            @Value("${railway.infrastructure.async.queue-capacity:100}") int queueCapacity,
            @Value("${railway.infrastructure.async.keep-alive-seconds:30}") long keepAliveSeconds) {
        Contract.require(corePoolSize >= 1, "corePoolSize must be >= 1");
        Contract.require(maxPoolSize >= corePoolSize, "maxPoolSize must be >= corePoolSize");
        Contract.require(queueCapacity >= 1, "queueCapacity must be >= 1");

        this.workQueue = new LinkedBlockingQueue<>(queueCapacity);
        AtomicInteger threadIndex = new AtomicInteger(1);
        ThreadFactory factory = runnable -> {
            Thread t = new Thread(runnable, "railway-bg-" + threadIndex.getAndIncrement());
            t.setDaemon(false);
            return t;
        };

        this.executor = new ThreadPoolExecutor(
                corePoolSize,
                maxPoolSize,
                keepAliveSeconds,
                TimeUnit.SECONDS,
                workQueue,
                factory,
                new ThreadPoolExecutor.CallerRunsPolicy()
        );
    }

    public <T> CompletableFuture<T> submitAsync(Callable<T> task) {
        Contract.requireNonNull(task, "task");
        return CompletableFuture.supplyAsync(() -> {
            try {
                return task.call();
            } catch (Exception ex) {
                throw new AsyncExecutionException("Background task failed", ex);
            }
        }, executor);
    }

    public CompletableFuture<Void> runAsync(Runnable task) {
        Contract.requireNonNull(task, "task");
        return CompletableFuture.runAsync(task, executor);
    }

    public int getActiveCount() {
        return executor.getActiveCount();
    }

    public int getQueueSize() {
        return workQueue.size();
    }

    public int getQueueRemainingCapacity() {
        return workQueue.remainingCapacity();
    }

    public long getCompletedTaskCount() {
        return executor.getCompletedTaskCount();
    }

    @PreDestroy
    public void shutdownGracefully() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("BoundedAsyncExecutor did not terminate within 5s; forcing shutdownNow()");
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }

    public static class AsyncExecutionException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public AsyncExecutionException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
