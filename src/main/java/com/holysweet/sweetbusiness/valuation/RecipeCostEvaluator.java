package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidIngredientInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.IngredientInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.IngredientOption;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.RecipeOutput;
import com.holysweet.sweetbusiness.util.CalculationCancellation;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AssemblyOperation;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AssemblyTrace;
import com.holysweet.sweetbusiness.valuation.EconomyResult.FluidUse;
import com.holysweet.sweetbusiness.valuation.EconomyResult.IngredientUse;
import com.holysweet.sweetbusiness.valuation.EconomyResult.ProductionPath;
import com.holysweet.sweetbusiness.valuation.EconomyResult.RecipeProcessing;
import com.holysweet.sweetbusiness.valuation.EconomyResult.SourceStep;
import com.holysweet.sweetbusiness.valuation.fluid.FluidValuator.FluidValue;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Evaluates ordinary recipes, sequenced assemblies, and bucket filling inside a ValuationWorkspace. */
final class RecipeCostEvaluator {

    private record RecipeCost(double value, int depth, int tier, boolean bulk, double markup,
                              List<IngredientUse> items, List<FluidUse> fluids, @Nullable AssemblyTrace assembly) {}

    private record NetIngredient(double cost, int techLevel, @Nullable Item appliedRemainder) {}

    private RecipeCostEvaluator() {}

    static boolean updateRecipe(ValuationWorkspace ws, RecipeInput recipe,
                                Set<Item> renewableAnchors, Set<Item> bulkRenewableItems) {
        if (recipe.outputs().stream().noneMatch(output -> ws.canUpdateOutput(output, renewableAnchors))) return false;
        var properties = ws.inputs.processing().properties(recipe);
        if (!ws.withinTier(properties.techTier())) return false;

        var assembly = recipe.assembly();
        RecipeCost cost = assembly == null ? ordinaryCost(ws, recipe) : assemblyCost(ws, recipe, assembly);
        if (cost == null || !ValueMath.isUsable(cost.value())) return false;
        if (ws.shortestPath && cost.depth() != ws.baselineDepth) return false;
        // Every distinct final output gets one share, including outputs whose anchor stays fixed.
        double share = cost.value() / recipe.outputs().size();
        boolean changed = false;
        for (RecipeOutput output : recipe.outputs()) {
            CalculationCancellation.check();
            if (!ws.canUpdateOutput(output, renewableAnchors)) continue;
            double value = share / output.units();
            if (!ValueMath.isUsable(value)) continue;
            boolean outputBulk = cost.bulk() || !ws.shortestPath && output instanceof ItemOutput item
                    && bulkRenewableItems.contains(item.item());
            ItemValuation candidate = new ItemValuation(value, cost.depth(),
                    Math.max(properties.techTier(), cost.tier()), outputBulk);
            SourceStep step = new SourceStep("recipe", recipe.id().toString(), output.amount(),
                    cost.markup(), cost.items(), cost.fluids(), recipe.outputs().size(),
                    new RecipeProcessing(recipe.route(), properties), cost.assembly());
            changed |= switch (output) {
                case ItemOutput item -> ws.updateProductionValue(item.item(), candidate, step, ws.itemValues.get(item.item()));
                case FluidOutput fluid -> ws.updateFluidValue(fluid.fluid(), candidate, step);
            };
        }
        return changed;
    }

    static boolean updateBucketFilling(ValuationWorkspace ws) {
        var settings = ws.inputs.fluids();
        if (!ws.withinTier(settings.fillingTier())) return false;
        ItemValuation bucket = ws.ingredientValues.get(Items.BUCKET);
        if (bucket == null || !ValueMath.isUsable(bucket.value()) || !ws.withinTier(bucket.techLevel())
                || ws.shortestPath && bucket.depth() >= ws.baselineDepth) return false;
        boolean changed = false;
        for (var entry : ws.ingredientFluids.entrySet().stream()
                .sorted(Comparator.comparing(e -> BuiltInRegistries.FLUID.getKey(e.getKey()))).toList()) {
            Fluid fluid = entry.getKey();
            var properties = settings.discovery().fluids().get(fluid);
            if (properties == null || properties.bucket() == null) continue;
            Item output = properties.bucket();
            ItemValuation existing = ws.itemValues.get(output);
            if (ws.shortestPath && (ws.preservedBaselineItems.contains(output)
                    || ws.fixedAnchors.contains(output) && existing != null && !existing.isConfigOverride()
                    || existing != null && !existing.isConfigOverride() && existing.depth() < ws.baselineDepth)) continue;
            ItemValuation fluidValue = entry.getValue().valuation();
            if (ws.isUnusableIngredient(fluidValue, Integer.MAX_VALUE)) continue;
            double price = settings.fillingTax().calculateUnitValue(bucket.value() + fluidValue.value(), 1);
            if (!ValueMath.isUsable(price)) continue;
            int tier = Math.max(settings.fillingTier(), Math.max(bucket.techLevel(), fluidValue.techLevel()));
            ItemValuation candidate = new ItemValuation(price, Math.max(bucket.depth(), fluidValue.depth()) + 1, tier,
                    !settings.manualFilling() && bucket.isBulkFarmable() && fluidValue.isBulkFarmable());
            SourceStep bucketStep = ws.sourceSteps.get(Items.BUCKET);
            ProductionPath path = ws.shortestPath || bucketStep == null ? null : new ProductionPath(bucket, bucketStep);
            SourceStep step = new SourceStep("bucket_filling", BuiltInRegistries.FLUID.getKey(fluid).toString(), 1,
                    settings.fillingTax().totalPercentage(), List.of(new IngredientUse(Items.BUCKET, null, bucket.value(), path)),
                    List.of(new FluidUse(fluid, FluidType.BUCKET_VOLUME, fluidValue.value(),
                            ws.shortestPath ? null : new ProductionPath(fluidValue, entry.getValue().step()))));
            changed |= ws.updateProductionValue(output, candidate, step, existing);
        }
        return changed;
    }

    private static RecipeCost selectInputs(ValuationWorkspace ws, List<IngredientInput> items,
                                           List<FluidIngredientInput> fluids, int depthLimit) {
        if (depthLimit < 0) return null;
        double value = 0;
        int depth = 0;
        int tier = Constants.MIN_CONTRACT_TIER;
        boolean bulk = true;
        List<IngredientUse> selectedItems = new ArrayList<>();
        List<FluidUse> selectedFluids = new ArrayList<>();
        for (var ingredient : items) {
            CalculationCancellation.check();
            var selected = findCheapestIngredientCost(ws, ingredient, selectedItems, depthLimit);
            if (selected == null) return null;
            value += selected.value();
            depth = Math.max(depth, selected.depth());
            tier = Math.max(tier, selected.techLevel());
            bulk &= selected.isBulkFarmable();
        }
        for (var ingredient : fluids) {
            CalculationCancellation.check();
            var selected = findCheapestFluidCost(ws, ingredient, selectedFluids, depthLimit);
            if (selected == null) return null;
            value += selected.value();
            depth = Math.max(depth, selected.depth());
            tier = Math.max(tier, selected.techLevel());
            bulk &= selected.isBulkFarmable();
        }
        return new RecipeCost(value, depth, tier, bulk, 0, selectedItems, selectedFluids, null);
    }

    private static RecipeCost ordinaryCost(ValuationWorkspace ws, RecipeInput recipe) {
        var selected = selectInputs(ws, recipe.ingredients(), recipe.fluidIngredients(),
                ws.shortestPath ? ingredientDepthLimit(ws, recipe) : Integer.MAX_VALUE);
        if (selected == null) return null;
        var tax = ws.inputs.processing().tax(recipe);
        return new RecipeCost(tax.calculateUnitValue(selected.value(), 1), selected.depth() + 1,
                selected.tier(), selected.bulk() && !ws.inputs.processing().properties(recipe).isManual(),
                tax.totalPercentage(), selected.items(), selected.fluids(), null);
    }

    private static RecipeCost assemblyCost(ValuationWorkspace ws, RecipeInput recipe, RecipeInput.Assembly assembly) {
        int operations = assembly.operations();
        var starter = selectInputs(ws, assembly.starter(), List.of(),
                ws.shortestPath ? ws.baselineDepth - operations : Integer.MAX_VALUE);
        if (starter == null) return null;
        double value = starter.value();
        double consumedValue = value;
        int depth = starter.depth();
        int tier = starter.tier();
        boolean bulk = starter.bulk() && !ws.inputs.processing().properties(recipe).isManual();
        List<IngredientUse> items = new ArrayList<>(starter.items());
        List<FluidUse> fluids = new ArrayList<>();
        List<AssemblyOperation> trace = new ArrayList<>();
        for (int operation = 0; operation < operations; operation++) {
            CalculationCancellation.check();
            int index = operation % assembly.steps().size();
            var step = assembly.steps().get(index);
            // Ingredients introduced late only need to be ready before their own operation.
            var added = selectInputs(ws, step.ingredients(), step.fluids(),
                    ws.shortestPath ? ws.baselineDepth - (operations - operation) : Integer.MAX_VALUE);
            if (added == null) return null;
            double before = value + added.value();
            var tax = ws.inputs.processing().tax(step);
            value = tax.calculateUnitValue(before, 1);
            if (!Double.isFinite(value)) return null;
            consumedValue += added.value();
            depth = Math.max(depth, added.depth()) + 1;
            tier = Math.max(tier, added.tier());
            bulk &= added.bulk();
            items.addAll(added.items());
            fluids.addAll(added.fluids());
            trace.add(new AssemblyOperation(operation / assembly.steps().size() + 1, index + 1,
                    String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(step.type())),
                    new RecipeProcessing(step.route(), ws.inputs.processing().properties(step)), tax.totalPercentage(),
                    before, value, added.items(), added.fluids()));
        }
        double markup = consumedValue > 0 ? (value / consumedValue - 1) * 100 : 0;
        return new RecipeCost(value, depth, tier, bulk, markup, items, fluids,
                new AssemblyTrace(assembly.loops(), assembly.steps().size(), trace));
    }

    private static int ingredientDepthLimit(ValuationWorkspace ws, RecipeInput recipe) {
        int limit = 0;
        for (var ingredient : recipe.ingredients()) {
            CalculationCancellation.check();
            int minimum = ingredient.alternatives().stream()
                    .filter(option -> !ws.inputs.excludedItems().contains(option.item()))
                    .map(option -> netIngredientCost(ws, option, ingredient.amount(), Integer.MAX_VALUE))
                    .filter(Objects::nonNull)
                    .mapToInt(cost -> ws.ingredientValues.get(cost.sourceItem()).depth())
                    .min().orElse(Integer.MAX_VALUE);
            limit = Math.max(limit, minimum);
        }
        for (var ingredient : recipe.fluidIngredients()) {
            CalculationCancellation.check();
            int minimum = ingredient.alternatives().stream()
                    .map(option -> {
                        FluidValue entry = ws.ingredientFluids.get(option.fluid());
                        if (entry == null || ws.isUnusableIngredient(entry.valuation(), Integer.MAX_VALUE)) return null;
                        double cost = entry.valuation().value() * ((double) option.amount() / FluidType.BUCKET_VOLUME);
                        return ValueMath.isUsable(cost) ? entry.valuation() : null;
                    })
                    .filter(Objects::nonNull)
                    .mapToInt(ItemValuation::depth)
                    .min().orElse(Integer.MAX_VALUE);
            limit = Math.max(limit, minimum);
        }
        return limit;
    }

    private record ValidOption(Item sourceItem, NetIngredient net) {}

    @Nullable
    private static ValidOption netIngredientCost(ValuationWorkspace ws, IngredientOption option, int amount, int depthLimit) {
        ItemValuation valuation = ws.ingredientValues.get(option.item());
        if (valuation == null || ws.isUnusableIngredient(valuation, depthLimit)) return null;
        double currentCost = valuation.value();
        int currentTechLevel = valuation.techLevel();
        Item appliedRemainder = null;

        if (option.remainder() != null) {
            Item remainderItem = option.remainder();
            ItemValuation remainderValuation = ws.ingredientValues.get(remainderItem);
            if (remainderValuation != null && ValueMath.isUsable(remainderValuation.value())
                    && ws.withinTier(remainderValuation.techLevel())) {
                currentCost -= remainderValuation.value();
                appliedRemainder = remainderItem;
                if (!ws.shortestPath) currentTechLevel = Math.max(currentTechLevel, remainderValuation.techLevel());
            }
        }
        if (!Double.isFinite(currentCost) || currentCost < 0) return null;
        currentCost *= amount;
        if (!Double.isFinite(currentCost)) return null;
        return new ValidOption(option.item(), new NetIngredient(currentCost, currentTechLevel, appliedRemainder));
    }

    private static ItemValuation findCheapestFluidCost(ValuationWorkspace ws, FluidIngredientInput ingredient,
                                                       List<FluidUse> selectedFluids, int depthLimit) {
        ItemValuation cheapest = null;
        FluidUse selected = null;
        for (var option : ingredient.alternatives().stream()
                .sorted(Comparator.comparing(option -> BuiltInRegistries.FLUID.getKey(option.fluid()))).toList()) {
            FluidValue entry = ws.ingredientFluids.get(option.fluid());
            if (entry == null || ws.isUnusableIngredient(entry.valuation(), depthLimit)) continue;
            ItemValuation value = entry.valuation();
            double cost = value.value() * ((double) option.amount() / FluidType.BUCKET_VOLUME);
            if (!ValueMath.isUsable(cost)) continue;
            if (cheapest == null || ValueMath.isCheaper(cost, cheapest.value())) {
                cheapest = new ItemValuation(cost, value.depth(), value.techLevel(), value.isBulkFarmable());
                selected = new FluidUse(option.fluid(), option.amount(), cost,
                        ws.shortestPath ? null : new ProductionPath(value, entry.step()));
            }
        }
        if (selected != null) selectedFluids.add(selected);
        return cheapest;
    }

    private static ItemValuation findCheapestIngredientCost(ValuationWorkspace ws, IngredientInput ingredient,
                                                            List<IngredientUse> selectedIngredients, int depthLimit) {
        double cheapestValue = Double.MAX_VALUE;
        int bestDepth = 0;
        int bestTechLevel = 0;
        boolean bestIsBulkFarmable = false;
        boolean resolved = false;
        Item selectedItem = null;
        Item selectedRemainder = null;
        ProductionPath selectedPath = null;
        var alternatives = ingredient.alternatives().stream()
                .sorted(Comparator.comparing(option -> BuiltInRegistries.ITEM.getKey(option.item()).toString())).toList();

        for (var option : alternatives) {
            CalculationCancellation.check();
            Item item = option.item();
            if (ws.inputs.excludedItems().contains(item)) continue;
            ValidOption valid = netIngredientCost(ws, option, ingredient.amount(), depthLimit);
            if (valid == null) continue;
            double currentCost = valid.net().cost();
            ItemValuation valuation = ws.ingredientValues.get(item);
            if (!resolved || ValueMath.isCheaper(currentCost, cheapestValue)) {
                cheapestValue = currentCost;
                bestDepth = valuation.depth();
                bestTechLevel = valid.net().techLevel();
                bestIsBulkFarmable = valuation.isBulkFarmable();
                resolved = true;
                selectedItem = item;
                selectedRemainder = valid.net().appliedRemainder();
                var step = ws.sourceSteps.get(item);
                selectedPath = ws.shortestPath || step == null ? null : new ProductionPath(valuation, step);
            }
        }

        if (resolved) {
            selectedIngredients.add(new IngredientUse(selectedItem, selectedRemainder, cheapestValue,
                    selectedPath, ingredient.amount()));
        }
        return resolved ? new ItemValuation(cheapestValue, bestDepth, bestTechLevel, bestIsBulkFarmable) : null;
    }
}
