package com.holysweet.sweetbusiness.export.report;

import com.holysweet.sweetbusiness.export.ExportData;
import com.holysweet.sweetbusiness.export.ExportReport;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public final class RecipeAssemblyReport implements ExportReport {

    @Override
    public String name() {
        return "recipe-assembly";
    }

    @Override
    public Optional<ExportData> snapshot(MinecraftServer server) {
        return ValuationEngine.getInstance().getCalculationInputs().map(inputs -> {
            List<List<?>> rows = new ArrayList<>();
            inputs.recipes().stream().filter(recipe -> recipe.assembly() != null)
                    .sorted(Comparator.comparing(recipe -> recipe.key().toString())).forEach(recipe -> {
                var assembly = recipe.assembly();
                for (int index = 0; index < assembly.steps().size(); index++) {
                    var step = assembly.steps().get(index);
                    var properties = inputs.processing().properties(step);
                    String items = step.ingredients().stream().map(ingredient -> ingredient.amount() + "x["
                            + ingredient.alternatives().stream().map(option -> BuiltInRegistries.ITEM.getKey(option.item())
                            + (option.remainder() == null ? "" : " returns " + BuiltInRegistries.ITEM.getKey(option.remainder())))
                            .sorted().collect(Collectors.joining("|")) + "]").collect(Collectors.joining(";"));
                    String fluids = step.fluids().stream().map(ingredient -> ingredient.alternatives().stream()
                            .map(option -> option.amount() + "mB " + BuiltInRegistries.FLUID.getKey(option.fluid()))
                            .sorted().collect(Collectors.joining("|"))).collect(Collectors.joining(";"));
                    rows.add(List.of(recipe.id().toString(), assembly.loops(), assembly.steps().size(), index + 1,
                            step.id().toString(), String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(step.type())),
                            step.route().id().toString(), step.route().heat().name(), properties.techTier(),
                            properties.isManual() ? "manual" : "industrial", properties.source().name(), properties.matchedRule(),
                            inputs.processing().tax(step).totalPercentage(), items, fluids, inputs.recipeBlacklist().contains(recipe.id())));
                }
            });
            return new ExportData(List.of("recipe_id", "loops", "steps_per_loop", "step", "step_id", "recipe_type",
                    "route_id", "heat", "processing_tier", "processing_type", "rule_source", "rule",
                    "markup_percent", "items_per_execution", "fluids_per_execution", "valuation_excluded"), rows);
        });
    }
}
