package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemOutput;
import com.holysweet.sweetbusiness.util.CalculationCancellation;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AnchorSource;
import com.holysweet.sweetbusiness.valuation.EconomyResult.IngredientUse;
import com.holysweet.sweetbusiness.valuation.EconomyResult.ProductionPath;
import com.holysweet.sweetbusiness.valuation.EconomyResult.SourceStep;
import com.holysweet.sweetbusiness.valuation.entity.EntityDropEvaluator;
import com.holysweet.sweetbusiness.valuation.recipe.BaselineMobAnchorResolver;
import com.holysweet.sweetbusiness.valuation.renewable.CropValuator;
import com.holysweet.sweetbusiness.valuation.renewable.TreeValuator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Coordinates anchor seeding and route traversal for both baseline and tiered manufacturing valuations.
 */
final class ProductionValuationCalculator {

    private final ValuationWorkspace ws;
    @Nullable
    private final EconomyResult inherited;

    private ProductionValuationCalculator(EconomyInputs inputs, boolean shortestPath, int maximumTier,
                                          boolean includeConfiguredAnchors, @Nullable EconomyResult inherited) {
        this.ws = new ValuationWorkspace(inputs, shortestPath, maximumTier, includeConfiguredAnchors);
        this.inherited = inherited;
    }

    static EconomyResult calculateBaseline(EconomyInputs inputs, boolean includeConfiguredAnchors) {
        return new ProductionValuationCalculator(inputs, true, Constants.MAX_CONTRACT_TIER,
                includeConfiguredAnchors, null).calculate();
    }

    static EconomyResult calculateManufacturing(EconomyInputs inputs, boolean includeConfiguredAnchors,
                                                int maximumTier, @Nullable EconomyResult inherited) {
        ManufacturingCosts.validateTier(maximumTier);
        return new ProductionValuationCalculator(inputs, false, maximumTier,
                includeConfiguredAnchors, inherited).calculate();
    }

    private EconomyResult calculate() {
        AnchorSeeder.seedFluids(ws);
        AnchorSeeder.seedConfiguredItemAnchors(ws);
        Set<Item> worldgenAnchors = AnchorSeeder.seedBlockAnchors(ws);
        AnchorSeeder.mergeRenewableValues(ws, ws.inputs.naturalCropAnchors(), worldgenAnchors);
        AnchorSeeder.recordNaturalCropSources(ws);
        ws.inputs.naturalCropAnchors().forEach((item, value) -> {
            if (ws.withinTier(value.techLevel())) worldgenAnchors.add(item);
        });
        AnchorSeeder.mergeTreeValues(ws, ws.inputs.naturalTreeAnchors(), worldgenAnchors);
        ws.inputs.naturalTreeAnchors().forEach((item, anchor) -> {
            if (!ws.withinTier(anchor.valuation().techLevel())) return;
            ws.anchorSources.putIfAbsent(item,
                    new AnchorSource("tree", BuiltInRegistries.ITEM.getKey(anchor.plantingItem()).toString()));
            worldgenAnchors.add(item);
        });
        if (!ws.shortestPath) AnchorSeeder.seedMobAnchors(ws, worldgenAnchors);
        AnchorSeeder.enforceConfiguredTierCeiling(ws);
        ws.excludeTransitionalItems();
        if (ws.shortestPath) {
            ws.fixedAnchors = Set.copyOf(ws.itemValues.keySet());
            ws.itemValues.forEach((item, value) -> {
                if (value.isConfigOverride() && value.calculatedCost() > 0) {
                    ws.diagnosticCosts.put(item, new ItemValuation(value.calculatedCost(), 0,
                            value.techLevel(), value.isBulkFarmable()));
                }
            });
        }
        ws.anchorSources.forEach((item, source) -> ws.sourceSteps.put(item,
                new SourceStep(source.type(), source.detail(), 1, 0, List.of())));
        AnchorSeeder.inheritLowerTier(ws, inherited);
        ws.excludeTransitionalItems();
        Set<Item> renewableAnchors = new HashSet<>();
        ws.inputs.naturalCropAnchors().forEach((item, value) -> {
            if (ws.withinTier(value.techLevel())) renewableAnchors.add(item);
        });
        ws.inputs.naturalTreeAnchors().forEach((item, anchor) -> {
            if (ws.withinTier(anchor.valuation().techLevel())) renewableAnchors.add(item);
        });
        int iterations = ws.shortestPath ? runBaselineStages(renewableAnchors)
                : runManufacturingCostLoop(renewableAnchors, worldgenAnchors);
        int unresolved = (int) ws.inputs.valuationRecipes().stream()
                .filter(recipe -> recipe.outputs().stream().anyMatch(output -> !ws.outputValuation(output).isKnown()))
                .map(RecipeInput::id).distinct().count();
        ws.excludeTransitionalItems();
        return new EconomyResult(ws.itemValues, ws.anchorSources, ws.sourceSteps, ws.fluidValues, iterations, unresolved);
    }

    private int runManufacturingCostLoop(Set<Item> renewableAnchors, Set<Item> worldgenAnchors) {
        Set<Item> bulkRenewableItems = new HashSet<>(ws.inputs.crops().keySet());
        ws.inputs.crops().values().forEach(crop -> bulkRenewableItems.addAll(crop.harvestItems()));
        ws.inputs.trees().values().forEach(tree -> bulkRenewableItems.addAll(tree.outputs().keySet()));
        Set<ResourceLocation> seedRecipes = new HashSet<>();
        ws.inputs.crops().values().forEach(crop -> seedRecipes.addAll(crop.seedRecipes()));
        ws.inputs.valuationRecipes().stream().filter(this::isTreeSeedRecipe).forEach(recipe -> seedRecipes.add(recipe.id()));
        boolean changed = true;
        int iteration = 0;
        List<RecipeInput> recipes = ws.inputs.valuationRecipes().stream()
                .filter(recipe -> ws.withinTier(ws.inputs.processing().properties(recipe).techTier()))
                .sorted(Comparator.comparing(recipe -> recipe.key().toString())).toList();
        while (changed && iteration < Constants.ENGINE_MAX_ITERATIONS) {
            CalculationCancellation.check();
            changed = updateManufacturingHarvests(worldgenAnchors);
            changed |= RecipeCostEvaluator.updateBucketFilling(ws);
            iteration++;

            for (RecipeInput recipe : recipes) {
                CalculationCancellation.check();
                // Seed multiplication must not repeatedly discount an already valued growing cycle.
                if (seedRecipes.contains(recipe.id())
                        && recipe.outputs().stream().allMatch(output -> ws.outputValuation(output).value() > 0)) continue;
                changed |= RecipeCostEvaluator.updateRecipe(ws, recipe, renewableAnchors, bulkRenewableItems);
            }
        }
        return iteration;
    }

    private int runBaselineStages(Set<Item> renewableAnchors) {
        int iterations = runBaselineLoop(renewableAnchors);

        ws.preservedBaselineItems = Set.copyOf(ws.itemValues.keySet());
        ws.preservedBaselineFluids = Set.copyOf(ws.fluidValues.keySet());
        Set<Item> mobRoots = new HashSet<>();
        while (true) {
            CalculationCancellation.check();
            Set<Item> additions = BaselineMobAnchorResolver.select(ws.inputs, ws.itemValues, ws.fluidValues);
            if (additions.isEmpty()) {
                var fallback = ws.inputs.mobAnchors().entrySet().stream()
                        .filter(entry -> !ws.inputs.excludedItems().contains(entry.getKey()))
                        .filter(entry -> !ws.itemValues.getOrDefault(entry.getKey(), ItemValuation.UNKNOWN).isKnown())
                        .filter(entry -> BaselineMobAnchorResolver.isAcquisitionValue(entry.getValue().valuation()))
                        .min(Comparator.<Map.Entry<Item, EntityDropEvaluator.DropAnchor>>
                                comparingDouble(entry -> entry.getValue().valuation().value())
                                .thenComparing(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()).toString()));
                if (fallback.isEmpty()) return iterations;
                additions = Set.of(fallback.get().getKey());
            }
            for (Item item : additions) {
                CalculationCancellation.check();
                var anchor = ws.inputs.mobAnchors().get(item);
                ws.itemValues.put(item, anchor.valuation());
                AnchorSource source = new AnchorSource("mob_loot", anchor.lootTableId().toString());
                ws.anchorSources.put(item, source);
                ws.sourceSteps.put(item, new SourceStep(source.type(), source.detail(), 1, 0, List.of()));
                mobRoots.add(item);
            }
            Set<Item> fixed = new HashSet<>(ws.preservedBaselineItems);
            fixed.addAll(mobRoots);
            ws.fixedAnchors = Set.copyOf(fixed);

            // Recompute only the mob-dependent portion when an additional fallback is needed.
            ws.itemValues.keySet().retainAll(ws.fixedAnchors);
            ws.anchorSources.keySet().retainAll(ws.fixedAnchors);
            ws.sourceSteps.keySet().retainAll(ws.fixedAnchors);
            ws.fluidValues.keySet().retainAll(ws.preservedBaselineFluids);
            ws.fixedFluidAnchors = ws.preservedBaselineFluids;
            iterations += runBaselineLoop(renewableAnchors);
        }
    }

    private int runBaselineLoop(Set<Item> renewableAnchors) {
        List<RecipeInput> recipes = ws.inputs.valuationRecipes().stream()
                .sorted(Comparator.comparing(recipe -> recipe.key().toString())).toList();
        int existingDepth = ws.itemValues.values().stream().mapToInt(ItemValuation::depth).max().orElse(0);
        existingDepth = Math.max(existingDepth, ws.fluidValues.values().stream()
                .mapToInt(value -> value.valuation().depth()).max().orElse(0));
        int longestAssembly = recipes.stream().filter(recipe -> recipe.assembly() != null)
                .mapToInt(recipe -> recipe.assembly().operations()).max().orElse(1);
        int maximumDepth = existingDepth + recipes.stream().mapToInt(recipe -> recipe.assembly() == null
                ? 1 : recipe.assembly().operations()).sum() + ws.inputs.crops().size() + ws.inputs.trees().size() + 1;
        int lastChangedDepth = existingDepth;
        for (ws.baselineDepth = 1; ws.baselineDepth <= maximumDepth; ws.baselineDepth++) {
            CalculationCancellation.check();
            ws.ingredientValues = Map.copyOf(ws.itemValues);
            ws.ingredientFluids = Map.copyOf(ws.fluidValues);
            boolean changed = updateBaselineHarvests();
            changed |= RecipeCostEvaluator.updateBucketFilling(ws);
            for (RecipeInput recipe : recipes) {
                CalculationCancellation.check();
                changed |= RecipeCostEvaluator.updateRecipe(ws, recipe, renewableAnchors, Set.of());
            }
            if (changed) lastChangedDepth = Math.max(lastChangedDepth, ws.baselineDepth);
            if (!changed && ws.baselineDepth >= lastChangedDepth + longestAssembly) return ws.baselineDepth;
        }
        return maximumDepth;
    }

    private boolean isTreeSeedRecipe(RecipeInput recipe) {
        if (recipe.outputs().size() != 1 || !(recipe.outputs().getFirst() instanceof ItemOutput output)
                || !recipe.fluidIngredients().isEmpty()) return false;
        var tree = ws.inputs.trees().get(output.item());
        if (tree == null || recipe.ingredients().isEmpty()) return false;
        return recipe.ingredients().stream().allMatch(ingredient -> ingredient.alternatives().stream()
                .anyMatch(option -> option.item() != output.item() && tree.outputs().containsKey(option.item())));
    }

    private boolean updateManufacturingHarvests(Set<Item> anchors) {
        boolean changed = false;
        for (Item seed : sortedKeys(ws.inputs.crops())) {
            CalculationCancellation.check();
            var candidates = CropValuator.valueHarvests(Map.of(seed, ws.inputs.crops().get(seed)), ws.itemValues);
            changed |= mergeManufacturingHarvests(seed, "crop", candidates, anchors);
        }
        for (Item seed : sortedKeys(ws.inputs.trees())) {
            CalculationCancellation.check();
            var candidates = TreeValuator.valueHarvests(Map.of(seed, ws.inputs.trees().get(seed)),
                    ws.inputs.treeSettings(), ws.itemValues);
            changed |= mergeManufacturingHarvests(seed, "tree", unwrapTreeValues(candidates), anchors);
        }
        return changed;
    }

    private boolean mergeManufacturingHarvests(Item seed, String source, Map<Item, ItemValuation> candidates, Set<Item> anchors) {
        ItemValuation seedValue = ws.itemValues.get(seed);
        SourceStep seedStep = ws.sourceSteps.get(seed);
        if (seedValue == null || seedStep == null || !ws.withinTier(seedValue.techLevel())) return false;
        ProductionPath seedPath = new ProductionPath(seedValue, seedStep);
        SourceStep step = new SourceStep(source, BuiltInRegistries.ITEM.getKey(seed).toString(), 1, 0,
                List.of(new IngredientUse(seed, null, seedValue.value(), seedPath)));
        boolean changed = false;
        for (var entry : candidates.entrySet()) {
            CalculationCancellation.check();
            Item item = entry.getKey();
            if (item == seed) continue;
            ItemValuation existing = ws.itemValues.get(item);
            if (anchors.contains(item) && existing != null && !existing.isConfigOverride()) continue;
            changed |= ws.updateManufacturingCost(item, entry.getValue(), step);
        }
        return changed;
    }

    private boolean updateBaselineHarvests() {
        boolean changed = false;
        for (Item seed : sortedKeys(ws.inputs.crops())) {
            CalculationCancellation.check();
            var candidates = CropValuator.valueHarvests(Map.of(seed, ws.inputs.crops().get(seed)), ws.ingredientValues);
            changed |= mergeBaselineHarvests(seed, "crop", candidates);
        }
        for (Item seed : sortedKeys(ws.inputs.trees())) {
            CalculationCancellation.check();
            var candidates = TreeValuator.valueHarvests(Map.of(seed, ws.inputs.trees().get(seed)),
                    ws.inputs.treeSettings(), ws.ingredientValues);
            changed |= mergeBaselineHarvests(seed, "tree", unwrapTreeValues(candidates));
        }
        return changed;
    }

    private boolean mergeBaselineHarvests(Item seed, String source, Map<Item, ItemValuation> candidates) {
        ItemValuation frozenSeed = ws.ingredientValues.get(seed);
        if (frozenSeed == null) return false;
        boolean changed = false;
        for (var entry : candidates.entrySet()) {
            CalculationCancellation.check();
            Item item = entry.getKey();
            if (item == seed || ws.inputs.excludedItems().contains(item) || ws.preservedBaselineItems.contains(item)) continue;
            ItemValuation candidate = entry.getValue();
            ItemValuation existing = ws.itemValues.get(item);
            if (ws.fixedAnchors.contains(item) && (existing == null || !existing.isConfigOverride())) continue;
            if (candidate.depth() > ws.baselineDepth || existing != null && !existing.isConfigOverride() && existing.depth() < ws.baselineDepth) continue;
            SourceStep step = new SourceStep(source, BuiltInRegistries.ITEM.getKey(seed).toString(), 1, 0,
                    List.of(new IngredientUse(seed, null, frozenSeed.value())));
            changed |= ws.updateProductionValue(item, candidate, step, existing);
        }
        return changed;
    }

    private static List<Item> sortedKeys(Map<Item, ?> map) {
        return map.keySet().stream().sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey)).toList();
    }

    private static Map<Item, ItemValuation> unwrapTreeValues(Map<Item, TreeValuator.TreeValue> values) {
        Map<Item, ItemValuation> unwrapped = new HashMap<>();
        values.forEach((item, value) -> unwrapped.put(item, value.valuation()));
        return unwrapped;
    }
}
