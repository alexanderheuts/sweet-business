package com.holysweet.sweetbusiness.valuation.build;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class EconomyBuildMetrics {

    public static final long TICK_BUDGET_NANOS = 5_000_000L;

    public record Stage(String name, String thread, long operations, Map<String, Long> counts, long recipes, long iterations,
                        double activeMs, double elapsedMs, long slices, long overruns, double longestSliceMs,
                        double longestOperationMs, String longestOperation) {
        public Stage {
            counts = Map.copyOf(counts);
        }
    }
    public record Overrun(String stage, String operation, double durationMs) {}
    public record Report(String status, double elapsedMs, long slices, long overruns, double longestSliceMs,
                         List<Stage> stages, List<Overrun> operationsOverBudget) {
        public Report {
            stages = List.copyOf(stages);
            operationsOverBudget = List.copyOf(operationsOverBudget);
        }
    }

    private static final class Timings {
        private final long started;
        private final String thread;
        private long ended;
        private long operations;
        private final Map<String, Long> counts = new LinkedHashMap<>();
        private long recipes;
        private long iterations;
        private long active;
        private long slices;
        private long overruns;
        private long longestSlice;
        private long longestOperation;
        private String longestDetail = "";

        private Timings(long started, String thread) {
            this.started = started;
            this.ended = started;
            this.thread = thread;
        }
    }

    private final long started = System.nanoTime();
    private final Map<String, Timings> stages = new LinkedHashMap<>();
    private final List<Overrun> overruns = new ArrayList<>();
    private long slices;
    private long slicesOverBudget;
    private long longestSlice;

    public synchronized void operation(String stage, String unit, String detail, long started, long nanos) {
        recordOperation(stage, detail, started, nanos, "server");
        stages.get(stage).counts.merge(unit, 1L, Long::sum);
        if (nanos > TICK_BUDGET_NANOS) overruns.add(new Overrun(stage, detail, millis(nanos)));
    }

    public synchronized void continuation(String stage, String detail, long started, long nanos) {
        Timings timing = stages.get(stage);
        timing.ended = started + nanos;
        timing.active += nanos;
        String operation = detail + " | completion / scheduling";
        if (nanos > timing.longestOperation) {
            timing.longestOperation = nanos;
            timing.longestDetail = operation;
        }
        if (nanos > TICK_BUDGET_NANOS) overruns.add(new Overrun(stage, operation, millis(nanos)));
    }

    public synchronized void calculation(String stage, long started, long nanos, int recipes, int iterations) {
        recordOperation(stage, "recipe graph calculation", started, nanos, "worker");
        Timings timing = stages.get(stage);
        timing.recipes = recipes;
        timing.iterations = iterations;
    }

    private void recordOperation(String stage, String detail, long started, long nanos, String thread) {
        Timings timing = stages.computeIfAbsent(stage, ignored -> new Timings(started, thread));
        timing.ended = started + nanos;
        timing.operations++;
        timing.active += nanos;
        if (nanos > timing.longestOperation) {
            timing.longestOperation = nanos;
            timing.longestDetail = detail;
        }
    }

    public synchronized void slice(long nanos, Map<String, Long> stagesInSlice) {
        slices++;
        longestSlice = Math.max(longestSlice, nanos);
        if (nanos > TICK_BUDGET_NANOS) slicesOverBudget++;
        stagesInSlice.forEach((stage, elapsed) -> {
            Timings timing = stages.get(stage);
            timing.slices++;
            timing.longestSlice = Math.max(timing.longestSlice, elapsed);
            if (elapsed > TICK_BUDGET_NANOS) timing.overruns++;
        });
    }

    public synchronized Report snapshot(String status) {
        List<Stage> rows = new ArrayList<>();
        stages.forEach((name, timing) -> rows.add(new Stage(name, timing.thread, timing.operations,
                timing.counts, timing.recipes, timing.iterations, millis(timing.active), millis(timing.ended - timing.started),
                timing.slices, timing.overruns, millis(timing.longestSlice),
                millis(timing.longestOperation), timing.longestDetail)));
        return new Report(status, millis(System.nanoTime() - started), slices, slicesOverBudget,
                millis(longestSlice), rows, overruns);
    }

    private static double millis(long nanos) {
        return nanos / 1_000_000.0;
    }
}
