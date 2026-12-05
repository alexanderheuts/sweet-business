package com.holysweet.sweetbusiness.export.report;

import com.holysweet.sweetbusiness.export.ExportData;
import com.holysweet.sweetbusiness.export.ExportReport;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class RecipeDiscoveryReport implements ExportReport {

    @Override
    public String name() {
        return "recipe-discovery";
    }

    @Override
    public Optional<ExportData> snapshot(MinecraftServer server) {
        return ValuationEngine.getInstance().getCalculationInputs().map(inputs -> {
            List<List<?>> rows = new ArrayList<>();
            inputs.recipeDiscoveryFailures().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> rows.add(List.of(entry.getKey().toString(), entry.getValue())));
            return new ExportData(List.of("recipe_id", "failure"), rows);
        });
    }
}
