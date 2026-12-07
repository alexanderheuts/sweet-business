package com.holysweet.sweetbusiness.export.report;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidOutput;
import com.holysweet.sweetbusiness.evaluation.recipe.UnresolvedImpactEvaluator;
import com.holysweet.sweetbusiness.export.ExportData;
import com.holysweet.sweetbusiness.export.ExportReport;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class RecipeOutputReport implements ExportReport {

    @Override
    public String name() {
        return "recipe-outputs";
    }

    @Override
    public Optional<ExportData> snapshot(MinecraftServer server) {
        return ValuationEngine.getInstance().getCalculationInputs().map(inputs -> {
            List<List<?>> rows = new ArrayList<>();
            inputs.recipes().stream().sorted(Comparator.comparing(recipe -> recipe.key().toString())).forEach(recipe -> {
                var properties = inputs.processing().properties(recipe);
                for (var output : recipe.outputs()) {
                    rows.add(List.of(recipe.id().toString(), String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.type())),
                            recipe.route().id().toString(), recipe.route().heat().name(), properties.techTier(),
                            properties.isManual() ? "manual" : "industrial", properties.source().name(), properties.matchedRule(),
                            output instanceof FluidOutput ? "fluid" : "item",
                            UnresolvedImpactEvaluator.resourceId(output.resource()).toString(), output.amount(),
                            output instanceof FluidOutput ? "mB" : "items", recipe.outputs().size(), 1.0 / recipe.outputs().size(),
                            recipe.assembly() == null ? 0 : recipe.assembly().loops(),
                            recipe.assembly() == null ? 0 : recipe.assembly().steps().size(),
                            inputs.recipeBlacklist().contains(recipe.id())));
                }
            });
            return new ExportData(List.of("recipe_id", "recipe_type", "route_id", "heat", "processing_tier", "processing_type",
                    "rule_source", "rule", "resource_type", "resource_id", "expected_yield",
                    "yield_unit", "distinct_outputs", "budget_share", "assembly_loops", "assembly_steps_per_loop", "valuation_excluded"), rows);
        });
    }
}
