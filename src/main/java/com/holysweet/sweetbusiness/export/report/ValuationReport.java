package com.holysweet.sweetbusiness.export.report;

import com.holysweet.sweetbusiness.export.ExportData;
import com.holysweet.sweetbusiness.export.ExportReport;
import com.holysweet.sweetbusiness.export.ProcessingDetails;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

public final class ValuationReport implements ExportReport {

    @Override
    public String name() {
        return "valuations";
    }

    @Override
    public Optional<ExportData> snapshot(MinecraftServer server) {
        return ValuationEngine.getInstance().getEconomy().map(economy -> {
            var baseline = economy.baseline();
            var manufacturing = economy.manufacturing();
            var items = new HashSet<>(baseline.itemValues().keySet());
            manufacturing.tiers().values().forEach(result -> items.addAll(result.itemValues().keySet()));
            List<List<?>> rows = new ArrayList<>();
            items.stream().sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey)).forEach(item -> {
                ItemValuation value = baseline.getValuation(item);
                var step = baseline.sourceSteps().get(item);
                List<Object> row = new ArrayList<>(List.of(BuiltInRegistries.ITEM.getKey(item).toString(),
                        value.isKnown() ? value.value() : "", value.isKnown() ? value.calculatedCost() : "",
                        value.isKnown() ? value.depth() : "", value.isKnown() ? value.techLevel() : "",
                        value.isKnown() ? value.isBulkFarmable() : "", value.isConfigOverride(),
                        step == null ? "" : step.source(), step == null ? "" : step.detail()));
                row.addAll(ProcessingDetails.cells(step));
                for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
                    var result = manufacturing.atTier(tier);
                    ItemValuation cost = result.getValuation(item);
                    var source = result.sourceSteps().get(item);
                    row.addAll(List.of(cost.isKnown() ? cost.value() : "", cost.isKnown() ? cost.calculatedCost() : "",
                            cost.isKnown() ? cost.depth() : "", cost.isKnown() ? cost.techLevel() : "",
                            source == null ? "" : source.source(), source == null ? "" : source.detail()));
                    row.addAll(ProcessingDetails.cells(source));
                }
                rows.add(row);
            });
            List<String> columns = new ArrayList<>(List.of("item_id", "baseline_value", "baseline_calculated_cost", "baseline_depth",
                    "tier", "bulk_farmable", "config_override", "source", "source_detail"));
            columns.addAll(ProcessingDetails.columns("baseline_"));
            for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
                String prefix = "manufacturing_t" + tier + "_";
                columns.addAll(List.of(prefix + "cost", prefix + "calculated_cost", prefix + "depth",
                        prefix + "route_tier", prefix + "source", prefix + "source_detail"));
                columns.addAll(ProcessingDetails.columns(prefix));
            }
            return new ExportData(columns, rows);
        });
    }
}
