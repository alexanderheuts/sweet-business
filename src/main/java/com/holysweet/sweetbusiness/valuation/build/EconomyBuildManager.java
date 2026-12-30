package com.holysweet.sweetbusiness.valuation.build;

import com.holysweet.sweetbusiness.progression.CraftableSetManager;
import com.holysweet.sweetbusiness.recipe.RecipeIndex;
import com.holysweet.sweetbusiness.util.CalculationCancellation;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.BaselineValuationCalculator;
import com.holysweet.sweetbusiness.valuation.EconomyBuilder;
import com.holysweet.sweetbusiness.valuation.EconomyInputs;
import com.holysweet.sweetbusiness.valuation.EconomyResult;
import com.holysweet.sweetbusiness.valuation.ManufacturingCostCalculator;
import com.holysweet.sweetbusiness.valuation.ManufacturingCosts;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/** Owns server-thread discovery, the calculation worker and publication of a complete replacement. */
public final class EconomyBuildManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(EconomyBuildManager.class);
    private static final EconomyBuildManager INSTANCE = new EconomyBuildManager();

    private MinecraftServer server;
    private ExecutorService worker;
    private Build active;
    private EconomyBuildMetrics.Report lastReport;

    private static final class Build {
        private final EconomyBuildMetrics metrics = new EconomyBuildMetrics();
        private final EconomyBuildQueue queue = new EconomyBuildQueue(metrics);
        private RecipeIndex recipes;
        private Future<?> calculation;
        private boolean publicationQueued;
        private boolean published;
        private volatile ValuationEngine.Economy completed;
        private volatile Throwable failure;

        private void cancel() {
            queue.cancel();
            if (calculation != null) calculation.cancel(true);
        }
    }

    private EconomyBuildManager() {}

    public static EconomyBuildManager getInstance() {
        return INSTANCE;
    }

    public void start(MinecraftServer server) {
        this.server = server;
        worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("SweetBusiness-economy").factory());
        rebuild(server);
    }

    public void rebuild(MinecraftServer server) {
        // Initial datapack sync can precede ServerStartedEvent; discovery must wait for that event.
        if (this.server != server || worker == null || worker.isShutdown()) return;
        if (active != null) {
            active.cancel();
            lastReport = active.metrics.snapshot("cancelled by reload");
        }
        Build build = new Build();
        active = build;
        LOGGER.info("Economy build scheduled after startup; discovery budget: 5 ms/tick.");
        broadcast(buildMessage());
        EconomyBuilder.prepare(server, build.queue::stage)
                .thenCompose(inputs -> RecipeIndex.prepare(inputs.recipes(), build.queue.stage("Progression recipes"))
                        .thenAccept(index -> {
                            build.recipes = index;
                            build.calculation = worker.submit(() -> calculate(build, inputs));
                        }))
                .whenComplete((ignored, failure) -> {
                    if (failure != null) {
                        build.failure = failure;
                        build.queue.cancel();
                    }
                });
    }

    private static void calculate(Build build, EconomyInputs inputs) {
        try {
            EconomyResult baseline = measure(build, "Baseline valuation", inputs,
                    () -> BaselineValuationCalculator.calculate(inputs, true));
            Map<Integer, EconomyResult> tiers = new LinkedHashMap<>();
            EconomyResult previous = null;
            for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
                EconomyResult inherited = previous;
                int currentTier = tier;
                previous = measure(build, "Manufacturing tier " + tier, inputs,
                        () -> ManufacturingCostCalculator.calculateTier(inputs, true, currentTier, inherited));
                tiers.put(tier, previous);
            }
            CalculationCancellation.check();
            build.completed = new ValuationEngine.Economy(inputs, baseline, new ManufacturingCosts(tiers));
        } catch (RuntimeException | Error exception) {
            build.failure = exception;
        }
    }

    private static EconomyResult measure(Build build, String stage, EconomyInputs inputs, Supplier<EconomyResult> action) {
        CalculationCancellation.check();
        long start = System.nanoTime();
        EconomyResult result = null;
        try {
            result = action.get();
            return result;
        } finally {
            build.metrics.calculation(stage, start, System.nanoTime() - start, inputs.valuationRecipes().size(),
                    result == null ? 0 : result.iterations());
        }
    }

    public void tick(MinecraftServer server) {
        if (this.server != server || active == null) return;
        Build build = active;
        build.queue.tick();
        if (build.failure != null) {
            fail(build);
        } else if (build.published) {
            lastReport = build.metrics.snapshot("completed");
            active = null;
            logReport(lastReport);
            broadcast(Component.translatable("message.sweetbusiness.economy.rebuilt", seconds(lastReport.elapsedMs())));
        } else if (build.completed != null && !build.publicationQueued) {
            build.publicationQueued = true;
            build.queue.stage("Publication").submit("publication", "publish economy and progression", () -> {
                EconomyBuilder.logResult(build.completed.baseline());
                // Both snapshots change in the same server-thread turn; no gameplay can interleave here.
                CraftableSetManager.getInstance().invalidateAll(server);
                RecipeIndex.publish(build.recipes);
                ValuationEngine.getInstance().publish(build.completed);
                return null;
            }).thenAccept(ignored -> build.published = true).whenComplete((ignored, failure) -> {
                if (failure != null) build.failure = failure;
            });
        }
    }

    private void fail(Build build) {
        lastReport = build.metrics.snapshot("failed: " + describe(build.failure));
        active = null;
        build.cancel();
        logReport(lastReport);
        LOGGER.error("Economy build failed: {}", describe(build.failure), build.failure);
        boolean retained = ValuationEngine.getInstance().getEconomy().isPresent();
        broadcast(Component.translatable(retained ? "message.sweetbusiness.economy.failed_retained"
                : "message.sweetbusiness.economy.failed"));
    }

    public Optional<EconomyBuildMetrics.Report> report(MinecraftServer server) {
        if (this.server != server) return Optional.empty();
        return Optional.ofNullable(active == null ? lastReport : active.metrics.snapshot("building"));
    }

    public boolean submitDiagnostic(MinecraftServer server, Runnable task) {
        if (this.server != server || worker == null || worker.isShutdown()) return false;
        worker.submit(task);
        return true;
    }

    public boolean isBuilding(MinecraftServer server) {
        return this.server == server && active != null;
    }

    public void notifyJoiningPlayer(ServerPlayer player) {
        if (server == player.server && active != null) player.sendSystemMessage(buildMessage());
    }

    public void stop(MinecraftServer server) {
        if (this.server != server) return;
        if (active != null) active.cancel();
        if (worker != null) worker.shutdownNow();
        active = null;
        worker = null;
        this.server = null;
        lastReport = null;
    }

    private Component buildMessage() {
        return Component.translatable(ValuationEngine.getInstance().getEconomy().isPresent()
                ? "message.sweetbusiness.economy.rebuilding" : "message.sweetbusiness.economy.building");
    }

    private void broadcast(Component message) {
        server.getPlayerList().broadcastSystemMessage(message, false);
    }

    private static String describe(Throwable failure) {
        while (failure.getCause() != null && failure instanceof java.util.concurrent.CompletionException) {
            failure = failure.getCause();
        }
        return failure.getClass().getSimpleName() + ": " + failure.getMessage();
    }

    private static String seconds(double milliseconds) {
        return String.format(Locale.ROOT, "%.2f", milliseconds / 1000);
    }

    private static void logReport(EconomyBuildMetrics.Report report) {
        for (var stage : report.stages()) {
            LOGGER.info("Economy stage {} [{}]: {} work units, {} input recipes, {} iterations | active {} s, elapsed {} s"
                            + " | {} slices ({} over budget), longest slice {} ms | longest operation {} ms: {}",
                    stage.name(), stage.thread(), stage.counts(), stage.recipes(), stage.iterations(),
                    seconds(stage.activeMs()), seconds(stage.elapsedMs()), stage.slices(), stage.overruns(),
                    stage.longestSliceMs(), stage.longestOperationMs(), stage.longestOperation());
        }
        LOGGER.info("Economy build {} in {} s | {} slices, {} over 5 ms, longest {} ms | {} operations over 5 ms."
                        + " Details: /sb export economy-build",
                report.status(), seconds(report.elapsedMs()), report.slices(), report.overruns(),
                report.longestSliceMs(), report.operationsOverBudget().size());
    }
}
