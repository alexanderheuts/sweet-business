package com.holysweet.sweetbusiness.valuation.build;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Drained only by server ticks; completing a unit schedules its continuation, never a blocking wait. */
public final class EconomyBuildQueue {

    private record Operation<T>(String stage, String unit, String detail, Supplier<T> action, CompletableFuture<T> result) {
        void execute(EconomyBuildMetrics metrics) {
            T value = null;
            Throwable failure = null;
            long start = System.nanoTime();
            try {
                value = action.get();
            } catch (RuntimeException | LinkageError exception) {
                failure = exception;
            }
            metrics.operation(stage, unit, detail, start, System.nanoTime() - start);
            long completionStart = System.nanoTime();
            if (failure == null) result.complete(value);
            else result.completeExceptionally(failure);
            metrics.continuation(stage, detail, completionStart, System.nanoTime() - completionStart);
        }
    }

    private final ArrayDeque<Operation<?>> pending = new ArrayDeque<>();
    private final EconomyBuildMetrics metrics;
    private boolean cancelled;

    public EconomyBuildQueue(EconomyBuildMetrics metrics) {
        this.metrics = metrics;
    }

    public DiscoveryWork stage(String name) {
        return new DiscoveryWork() {
            @Override
            public <T> CompletableFuture<T> submit(String unit, String detail, Supplier<T> operation) {
                CompletableFuture<T> result = new CompletableFuture<>();
                if (cancelled) result.completeExceptionally(new CancellationException());
                else pending.add(new Operation<>(name, unit, detail, operation, result));
                return result;
            }
        };
    }

    public void tick() {
        long start = System.nanoTime();
        Map<String, Long> slices = new HashMap<>();
        do {
            Operation<?> operation = pending.poll();
            if (operation == null || cancelled) break;
            long before = System.nanoTime();
            operation.execute(metrics);
            long elapsed = System.nanoTime() - before;
            slices.merge(operation.stage(), elapsed, Long::sum);
        } while (System.nanoTime() - start < EconomyBuildMetrics.TICK_BUDGET_NANOS);
        if (!slices.isEmpty()) metrics.slice(System.nanoTime() - start, slices);
    }

    public void cancel() {
        cancelled = true;
        while (!pending.isEmpty()) pending.remove().result().completeExceptionally(new CancellationException());
    }
}
