package com.holysweet.sweetbusiness.export.report;

import com.holysweet.sweetbusiness.evaluation.fluid.FluidEvaluator;
import com.holysweet.sweetbusiness.export.ExportData;
import com.holysweet.sweetbusiness.export.ExportReport;
import com.holysweet.sweetbusiness.export.ProcessingDetails;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import com.holysweet.sweetbusiness.valuation.fluid.FluidValuator.FluidValue;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class FluidReport implements ExportReport {

    @Override
    public String name() {
        return "fluids";
    }

    @Override
    public Optional<ExportData> snapshot(MinecraftServer server) {
        return ValuationEngine.getInstance().getEconomy().map(economy -> {
            List<String> columns = new ArrayList<>(List.of("fluid_id", "value_per_bucket", "calculated_value_per_bucket",
                    "depth", "tier", "config_override", "source", "source_detail", "naturally_available",
                    "supports_source_renewal", "bucket_item", "discovery_failures"));
            columns.addAll(ProcessingDetails.columns("baseline_"));
            for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
                String prefix = "manufacturing_t" + tier + "_";
                columns.addAll(List.of(prefix + "value_per_bucket", prefix + "calculated_value_per_bucket",
                        prefix + "depth", prefix + "route_tier", prefix + "source", prefix + "source_detail"));
                columns.addAll(ProcessingDetails.columns(prefix));
            }
            List<List<?>> rows = new ArrayList<>();
            var discovery = economy.inputs().fluids().discovery();
            discovery.fluids().entrySet().stream()
                    .sorted(Comparator.comparing(entry -> BuiltInRegistries.FLUID.getKey(entry.getKey())))
                    .forEach(entry -> {
                        var fluid = entry.getKey();
                        var properties = entry.getValue();
                        FluidValue anchor = economy.baseline().fluidValues().get(fluid);
                        List<Object> row = new ArrayList<>(List.of(BuiltInRegistries.FLUID.getKey(fluid).toString(),
                                anchor == null ? "" : anchor.valuation().value(),
                                anchor == null ? "" : anchor.valuation().calculatedCost(),
                                anchor == null ? "" : anchor.valuation().depth(),
                                anchor == null ? "" : anchor.valuation().techLevel(),
                                anchor != null && anchor.valuation().isConfigOverride(),
                                anchor == null ? "" : anchor.source().type(), anchor == null ? "" : anchor.source().detail(),
                                !properties.sources().isEmpty(), properties.sources().isEmpty() ? ""
                                        : FluidEvaluator.sourceRenewal(properties).name(),
                                properties.bucket() == null ? "" : BuiltInRegistries.ITEM.getKey(properties.bucket()).toString(),
                                String.join(";", discovery.failures().getOrDefault(fluid, java.util.Set.of()).stream().sorted().toList())));
                        row.addAll(ProcessingDetails.cells(anchor == null ? null : anchor.step()));
                        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
                            var value = economy.manufacturing().atTier(tier).fluidValues().get(fluid);
                            row.addAll(List.of(value == null ? "" : value.valuation().value(),
                                    value == null ? "" : value.valuation().calculatedCost(),
                                    value == null ? "" : value.valuation().depth(),
                                    value == null ? "" : value.valuation().techLevel(),
                                    value == null ? "" : value.source().type(), value == null ? "" : value.source().detail()));
                            row.addAll(ProcessingDetails.cells(value == null ? null : value.step()));
                        }
                        rows.add(row);
                    });
            return new ExportData(columns, rows);
        });
    }
}
