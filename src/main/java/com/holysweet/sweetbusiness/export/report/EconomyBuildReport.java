package com.holysweet.sweetbusiness.export.report;

import com.holysweet.sweetbusiness.export.ExportData;
import com.holysweet.sweetbusiness.export.ExportReport;
import com.holysweet.sweetbusiness.valuation.build.EconomyBuildManager;

import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class EconomyBuildReport implements ExportReport {

    @Override
    public String name() {
        return "economy-build";
    }

    @Override
    public Optional<ExportData> snapshot(MinecraftServer server) {
        return EconomyBuildManager.getInstance().report(server).map(report -> {
            List<List<?>> rows = new ArrayList<>();
            rows.add(List.of("build", report.status(), "total", "", "", "", "", "", "", report.elapsedMs(),
                    report.slices(), report.overruns(), report.longestSliceMs(), "", ""));
            for (var stage : report.stages()) {
                rows.add(List.of("stage", report.status(), stage.name(), stage.thread(), stage.operations(), stage.counts().toString(),
                        stage.recipes(), stage.iterations(), stage.activeMs(), stage.elapsedMs(), stage.slices(),
                        stage.overruns(), stage.longestSliceMs(), stage.longestOperationMs(), stage.longestOperation()));
            }
            for (var overrun : report.operationsOverBudget()) {
                rows.add(List.of("operation_over_budget", report.status(), overrun.stage(), "server", "", "", "", "", "", "",
                        "", "", "", overrun.durationMs(), overrun.operation()));
            }
            return new ExportData(List.of("row_type", "status", "stage", "thread", "operations", "work_counts", "input_recipes", "iterations",
                    "active_ms", "elapsed_ms", "slices", "slices_over_5ms", "longest_slice_ms", "operation_ms", "operation"), rows);
        });
    }
}
