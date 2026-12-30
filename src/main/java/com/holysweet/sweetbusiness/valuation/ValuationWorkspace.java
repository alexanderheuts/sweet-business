package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.RecipeOutput;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AnchorSource;
import com.holysweet.sweetbusiness.valuation.EconomyResult.SourceStep;
import com.holysweet.sweetbusiness.valuation.fluid.FluidValuator.FluidValue;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Mutable per-calculation workspace shared by anchor seeding, recipe pricing, and traversal. */
final class ValuationWorkspace {

    final EconomyInputs inputs;
    final boolean shortestPath;
    final int maximumTier;
    final boolean includeConfiguredAnchors;

    final Map<Item, ItemValuation> itemValues = new HashMap<>();
    Map<Item, ItemValuation> ingredientValues = itemValues;
    final Map<Item, AnchorSource> anchorSources = new HashMap<>();
    final Map<Item, SourceStep> sourceSteps = new HashMap<>();
    final Map<Item, ItemValuation> diagnosticCosts = new HashMap<>();
    Set<Item> fixedAnchors = Set.of();
    Set<Item> preservedBaselineItems = Set.of();
    int baselineDepth = Integer.MAX_VALUE;

    final Map<Fluid, FluidValue> fluidValues = new HashMap<>();
    Map<Fluid, FluidValue> ingredientFluids = fluidValues;
    final Map<Fluid, ItemValuation> fluidDiagnosticCosts = new HashMap<>();
    Set<Fluid> fixedFluidAnchors = Set.of();
    Set<Fluid> preservedBaselineFluids = Set.of();

    ValuationWorkspace(EconomyInputs inputs, boolean shortestPath, int maximumTier, boolean includeConfiguredAnchors) {
        this.inputs = inputs;
        this.shortestPath = shortestPath;
        this.maximumTier = maximumTier;
        this.includeConfiguredAnchors = includeConfiguredAnchors;
    }

    boolean withinTier(int tier) {
        return shortestPath || tier >= Constants.MIN_CONTRACT_TIER && tier <= maximumTier;
    }

    void excludeTransitionalItems() {
        itemValues.keySet().removeAll(inputs.excludedItems());
        anchorSources.keySet().removeAll(inputs.excludedItems());
        sourceSteps.keySet().removeAll(inputs.excludedItems());
    }

    ItemValuation outputValuation(RecipeOutput output) {
        return switch (output) {
            case ItemOutput item -> itemValues.getOrDefault(item.item(), ItemValuation.UNKNOWN);
            case FluidOutput fluid -> fluidValues.containsKey(fluid.fluid())
                    ? fluidValues.get(fluid.fluid()).valuation() : ItemValuation.UNKNOWN;
        };
    }

    boolean canUpdateOutput(RecipeOutput output, Set<Item> renewableAnchors) {
        ItemValuation current = outputValuation(output);
        if (output instanceof ItemOutput item) {
            if (inputs.excludedItems().contains(item.item())) return false;
            if (shortestPath && preservedBaselineItems.contains(item.item())) return false;
            if (shortestPath && fixedAnchors.contains(item.item()) && !current.isConfigOverride()) return false;
            if (renewableAnchors.contains(item.item()) && current.isKnown() && !current.isConfigOverride()) return false;
            var configured = inputs.configuredAnchors().get(item.item());
            if (!shortestPath && includeConfiguredAnchors && configured != null
                    && !withinTier(configured.value().techLevel())) return false;
        } else if (output instanceof FluidOutput fluid) {
            if (shortestPath && preservedBaselineFluids.contains(fluid.fluid())) return false;
            if (shortestPath && fixedFluidAnchors.contains(fluid.fluid()) && !current.isConfigOverride()) return false;
            var configured = inputs.fluids().overrides().get(fluid.fluid());
            if (!shortestPath && includeConfiguredAnchors && configured != null
                    && !withinTier(configured.value().techLevel())) return false;
        }
        return !(shortestPath && current.isKnown() && !current.isConfigOverride() && current.depth() < baselineDepth);
    }

    boolean isUnusableIngredient(ItemValuation value, int depthLimit) {
        return !ValueMath.isUsable(value.value()) || !withinTier(value.techLevel())
                || (shortestPath && (value.depth() >= baselineDepth || value.depth() > depthLimit));
    }

    boolean updateOverrideDiagnostic(Item item, double candidateCost) {
        if (!ValueMath.isUsable(candidateCost)) return false;
        ItemValuation existing = itemValues.get(item);
        if (existing == null || !existing.isConfigOverride()) return false;
        if (ValueMath.isUsable(existing.calculatedCost()) && !ValueMath.isCheaper(candidateCost, existing.calculatedCost())) {
            return false;
        }
        itemValues.put(item, existing.withCalculatedCost(candidateCost));
        return true;
    }

    boolean updateFluidValue(Fluid fluid, ItemValuation candidate, SourceStep step) {
        if (!withinTier(candidate.techLevel()) || !ValueMath.isUsable(candidate.value())) return false;
        FluidValue existing = fluidValues.get(fluid);
        if (existing != null && existing.valuation().isConfigOverride()) {
            ItemValuation value = existing.valuation();
            ItemValuation diagnostic = fluidDiagnosticCosts.get(fluid);
            boolean improvesDiagnostic = shortestPath
                    ? diagnostic == null || prefersBaseline(candidate, diagnostic)
                    : !ValueMath.isUsable(value.calculatedCost()) || ValueMath.isCheaper(candidate.value(), value.calculatedCost());
            if (!improvesDiagnostic) return false;
            fluidDiagnosticCosts.put(fluid, candidate);
            fluidValues.put(fluid, new FluidValue(value.withCalculatedCost(candidate.value()), existing.source(), existing.step()));
            return true;
        }
        if (existing != null) {
            boolean improvesRoute = shortestPath
                    ? prefersBaseline(candidate, existing.valuation())
                        || sameBaselineRank(candidate, existing.valuation()) && prefersStep(step, existing.step())
                    : ValueMath.isCheaper(candidate.value(), existing.valuation().value());
            if (!improvesRoute) return false;
        }
        fluidValues.put(fluid, new FluidValue(candidate, new AnchorSource(step.source(), step.detail()), step));
        return true;
    }

    boolean updateProductionValue(Item resultItem, ItemValuation candidate, SourceStep step,
                                  ItemValuation existingValuation) {
        if (inputs.excludedItems().contains(resultItem)) return false;
        if (shortestPath) {
            if (existingValuation != null && existingValuation.isConfigOverride()) {
                ItemValuation diagnostic = diagnosticCosts.get(resultItem);
                if (diagnostic == null || prefersBaseline(candidate, diagnostic)) {
                    diagnosticCosts.put(resultItem, candidate);
                    itemValues.put(resultItem, existingValuation.withCalculatedCost(candidate.value()));
                    return true;
                }
                return false;
            }
            if (existingValuation == null || prefersBaseline(candidate, existingValuation)
                    || sameBaselineRank(candidate, existingValuation) && prefersStep(step, sourceSteps.get(resultItem))) {
                itemValues.put(resultItem, candidate);
                anchorSources.remove(resultItem);
                sourceSteps.put(resultItem, step);
                return true;
            }
            return false;
        }
        return updateManufacturingCost(resultItem, candidate, step);
    }

    boolean updateManufacturingCost(Item item, ItemValuation candidate, SourceStep step) {
        if (inputs.excludedItems().contains(item) || !withinTier(candidate.techLevel())
                || !ValueMath.isUsable(candidate.value())) return false;
        var configured = inputs.configuredAnchors().get(item);
        if (includeConfiguredAnchors && configured != null && !withinTier(configured.value().techLevel())) return false;
        ItemValuation existing = itemValues.get(item);
        if (existing != null && existing.isConfigOverride()) {
            return updateOverrideDiagnostic(item, candidate.value());
        }
        // An equal-cost route keeps the inherited path, including its original depth and source.
        if (existing != null && !ValueMath.isCheaper(candidate.value(), existing.value())) return false;
        itemValues.put(item, candidate);
        anchorSources.remove(item);
        sourceSteps.put(item, step);
        return true;
    }

    static boolean prefersCheaperOrLowerTier(ItemValuation candidate, ItemValuation existing) {
        return ValueMath.isCheaper(candidate.value(), existing.value())
                || (ValueMath.isEquivalent(candidate.value(), existing.value()) && candidate.techLevel() < existing.techLevel());
    }

    static boolean prefersBaseline(ItemValuation candidate, ItemValuation existing) {
        return candidate.depth() < existing.depth()
                || candidate.depth() == existing.depth() && ValueMath.isCheaper(candidate.value(), existing.value());
    }

    static boolean sameBaselineRank(ItemValuation first, ItemValuation second) {
        return first.depth() == second.depth() && ValueMath.isEquivalent(first.value(), second.value());
    }

    static boolean prefersStep(SourceStep candidate, SourceStep existing) {
        if (existing == null) return true;
        String candidateRoute = candidate.processing() == null ? "" : candidate.processing().route().id().toString();
        String existingRoute = existing.processing() == null ? "" : existing.processing().route().id().toString();
        int order = (candidate.source() + ":" + candidate.detail() + "@" + candidateRoute)
                .compareTo(existing.source() + ":" + existing.detail() + "@" + existingRoute);
        if (order != 0) return order < 0;
        order = Double.compare(existing.outputCount(), candidate.outputCount());
        if (order != 0) return order < 0;
        return candidate.outputShares() < existing.outputShares();
    }
}
