package com.holysweet.sweetbusiness.export.report;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidResource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemResource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.RecipeResource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeKey;
import com.holysweet.sweetbusiness.evaluation.recipe.UnresolvedImpactEvaluator.BlockedRecipe;
import com.holysweet.sweetbusiness.evaluation.recipe.UnresolvedImpactEvaluator;
import com.holysweet.sweetbusiness.export.ExportData;
import com.holysweet.sweetbusiness.export.ExportReport;
import com.holysweet.sweetbusiness.valuation.EconomyInputs;
import com.holysweet.sweetbusiness.valuation.EconomyResult;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import com.holysweet.sweetbusiness.valuation.ValueMath;
import com.holysweet.sweetbusiness.valuation.recipe.ProductionGraph;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class UnresolvedReport implements ExportReport {

    private static final List<String> COLUMNS = List.of("resource_type", "resource_id", "has_production_recipe",
            "direct_blocked_recipes", "downstream_affected_items", "downstream_affected_fluids");

    @Override
    public String name() {
        return "unresolved";
    }

    @Override
    public Optional<ExportData> snapshot(MinecraftServer server) {
        return ValuationEngine.getInstance().getEconomy().map(economy -> buildReport(economy.inputs(), economy.baseline()));
    }

    static ExportData buildReport(EconomyInputs inputs, EconomyResult result) {
        Map<RecipeResource, ItemValuation> values = new HashMap<>();
        result.itemValues().forEach((item, value) -> values.put(new ItemResource(item), value));
        result.fluidValues().forEach((fluid, value) -> values.put(new FluidResource(fluid), value.valuation()));
        Map<RecipeKey, BlockedRecipe> blockedRecipes = new HashMap<>();
        Set<RecipeResource> outputs = new HashSet<>();
        for (var production : ProductionGraph.collect(inputs)) {
            outputs.addAll(production.outputs());
            Set<RecipeResource> unknownOutputs = new HashSet<>();
            production.outputs().stream().filter(output -> !values.getOrDefault(output, ItemValuation.UNKNOWN).isKnown())
                    .forEach(unknownOutputs::add);
            if (unknownOutputs.isEmpty()) continue;
            Set<RecipeResource> blocked = new HashSet<>();
            for (var alternatives : production.ingredients()) {
                if (alternatives.stream().anyMatch(resource ->
                        ValueMath.isUsable(values.getOrDefault(resource, ItemValuation.UNKNOWN).value()))) continue;
                alternatives.stream().filter(resource -> !values.getOrDefault(resource, ItemValuation.UNKNOWN).isKnown())
                        .forEach(blocked::add);
            }
            if (!blocked.isEmpty()) blockedRecipes.put(production.id(), new BlockedRecipe(unknownOutputs, blocked));
        }
        List<List<?>> rows = new ArrayList<>();
        UnresolvedImpactEvaluator.evaluate(blockedRecipes, outputs).forEach(impact ->
                rows.add(List.of(impact.resource() instanceof FluidResource ? "fluid" : "item",
                        UnresolvedImpactEvaluator.resourceId(impact.resource()).toString(), impact.hasProductionRecipe(),
                        impact.directBlockedRecipes(), impact.downstreamAffectedItems(), impact.downstreamAffectedFluids())));
        return new ExportData(COLUMNS, rows);
    }
}