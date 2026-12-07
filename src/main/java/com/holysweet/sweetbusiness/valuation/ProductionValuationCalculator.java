package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidIngredientInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.IngredientInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.RecipeOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput;
import com.holysweet.sweetbusiness.evaluation.renewable.CropEvaluator.CropEvaluation;
import com.holysweet.sweetbusiness.util.CalculationCancellation;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AnchorSource;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AssemblyTrace;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AssemblyOperation;
import com.holysweet.sweetbusiness.valuation.EconomyResult.FluidUse;
import com.holysweet.sweetbusiness.valuation.EconomyResult.IngredientUse;
import com.holysweet.sweetbusiness.valuation.EconomyResult.ProductionPath;
import com.holysweet.sweetbusiness.valuation.EconomyResult.RecipeProcessing;
import com.holysweet.sweetbusiness.valuation.EconomyResult.SourceStep;
import com.holysweet.sweetbusiness.valuation.entity.EntityDropEvaluator;
import com.holysweet.sweetbusiness.valuation.fluid.FluidValuator.FluidValue;
import com.holysweet.sweetbusiness.valuation.fluid.FluidValuator;
import com.holysweet.sweetbusiness.valuation.recipe.BaselineMobAnchorResolver;
import com.holysweet.sweetbusiness.valuation.renewable.CropValuator;
import com.holysweet.sweetbusiness.valuation.renewable.TreeValuator.TreeValue;
import com.holysweet.sweetbusiness.valuation.renewable.TreeValuator;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

/**
 * Shares anchor preparation and production math between the two route-selection policies.
 */
final class ProductionValuationCalculator {

    private final EconomyInputs inputs;
    private final boolean shortestPath;
    private final int maximumTier;
    @Nullable
    private final EconomyResult inherited;
    private final Map<Item, ItemValuation> itemValues = new HashMap<>();
    private Map<Item, ItemValuation> ingredientValues = itemValues;
    private final Map<Item, AnchorSource> anchorSources = new HashMap<>();
    private final Map<Item, SourceStep> sourceSteps = new HashMap<>();
    private final Map<Item, ItemValuation> diagnosticCosts = new HashMap<>();
    private Set<Item> fixedAnchors = Set.of();
    private Set<Item> preservedBaselineItems = Set.of();
    private int baselineDepth = Integer.MAX_VALUE;
    private boolean includeConfiguredAnchors;
    private final Map<Fluid, FluidValue> fluidValues = new HashMap<>();
    private Map<Fluid, FluidValue> ingredientFluids = fluidValues;
    private final Map<Fluid, ItemValuation> fluidDiagnosticCosts = new HashMap<>();
    private Set<Fluid> fixedFluidAnchors = Set.of();
    private Set<Fluid> preservedBaselineFluids = Set.of();

    private ProductionValuationCalculator(EconomyInputs inputs, boolean shortestPath, int maximumTier,
                                         @Nullable EconomyResult inherited) {
        this.inputs = inputs;
        this.shortestPath = shortestPath;
        this.maximumTier = maximumTier;
        this.inherited = inherited;
    }

    static EconomyResult calculateBaseline(EconomyInputs inputs, boolean includeConfiguredAnchors) {
        return new ProductionValuationCalculator(inputs, true, Constants.MAX_CONTRACT_TIER, null)
                .calculate(includeConfiguredAnchors);
    }

    static EconomyResult calculateManufacturing(EconomyInputs inputs, boolean includeConfiguredAnchors,
                                                int maximumTier, @Nullable EconomyResult inherited) {
        ManufacturingCosts.validateTier(maximumTier);
        return new ProductionValuationCalculator(inputs, false, maximumTier, inherited).calculate(includeConfiguredAnchors);
    }

    private EconomyResult calculate(boolean includeConfiguredAnchors) {
        this.includeConfiguredAnchors = includeConfiguredAnchors;
        fluidValues.putAll(FluidValuator.calculate(inputs.fluids(), includeConfiguredAnchors, maximumTier));
        if (shortestPath) {
            fixedFluidAnchors = Set.copyOf(fluidValues.keySet());
            fluidValues.forEach((fluid, value) -> {
                if (value.valuation().isConfigOverride() && ValueMath.isUsable(value.valuation().calculatedCost())) {
                    fluidDiagnosticCosts.put(fluid, new ItemValuation(value.valuation().calculatedCost(), 0,
                            value.valuation().techLevel(), value.valuation().isBulkFarmable()));
                }
            });
        }
        if (includeConfiguredAnchors) {
            inputs.configuredAnchors().forEach((item, anchor) -> {
                if (!withinTier(anchor.value().techLevel())) return;
                itemValues.put(item, anchor.value());
                anchorSources.put(item, anchor.source());
            });
        }
        Set<Item> worldgenAnchors = seedBlockAnchors();
        mergeRenewableValues(inputs.naturalCropAnchors(), worldgenAnchors);
        recordNaturalCropSources(inputs.crops());
        inputs.naturalCropAnchors().forEach((item, value) -> {
            if (withinTier(value.techLevel())) worldgenAnchors.add(item);
        });
        mergeTreeValues(inputs.naturalTreeAnchors(), worldgenAnchors);
        inputs.naturalTreeAnchors().forEach((item, anchor) -> {
            if (!withinTier(anchor.valuation().techLevel())) return;
            anchorSources.putIfAbsent(item,
                    new AnchorSource("tree", BuiltInRegistries.ITEM.getKey(anchor.plantingItem()).toString()));
            worldgenAnchors.add(item);
        });
        if (!shortestPath) seedMobAnchors(worldgenAnchors);
        if (!shortestPath && includeConfiguredAnchors) {
            inputs.configuredAnchors().forEach((item, anchor) -> {
                if (!withinTier(anchor.value().techLevel())) {
                    itemValues.remove(item);
                    anchorSources.remove(item);
                }
            });
        }
        excludeTransitionalItems();
        if (shortestPath) {
            fixedAnchors = Set.copyOf(itemValues.keySet());
            itemValues.forEach((item, value) -> {
                if (value.isConfigOverride() && value.calculatedCost() > 0) {
                    diagnosticCosts.put(item, new ItemValuation(value.calculatedCost(), 0, value.techLevel(), value.isBulkFarmable()));
                }
            });
        }
        anchorSources.forEach((item, source) -> sourceSteps.put(item,
                new SourceStep(source.type(), source.detail(), 1, 0, List.of())));
        inheritLowerTier();
        excludeTransitionalItems();
        Set<Item> renewableAnchors = new HashSet<>();
        inputs.naturalCropAnchors().forEach((item, value) -> {
            if (withinTier(value.techLevel())) renewableAnchors.add(item);
        });
        inputs.naturalTreeAnchors().forEach((item, anchor) -> {
            if (withinTier(anchor.valuation().techLevel())) renewableAnchors.add(item);
        });
        int iterations = shortestPath ? runBaselineStages(renewableAnchors)
                : runManufacturingCostLoop(inputs.crops(), renewableAnchors, worldgenAnchors);
        int unresolved = (int) inputs.valuationRecipes().stream()
                .filter(recipe -> recipe.outputs().stream().anyMatch(output -> !outputValuation(output).isKnown()))
                .map(RecipeInput::id).distinct().count();
        excludeTransitionalItems();
        return new EconomyResult(itemValues, anchorSources, sourceSteps, fluidValues, iterations, unresolved);
    }

    private void excludeTransitionalItems() {
        itemValues.keySet().removeAll(inputs.excludedItems());
        anchorSources.keySet().removeAll(inputs.excludedItems());
        sourceSteps.keySet().removeAll(inputs.excludedItems());
    }

    private boolean withinTier(int tier) {
        return shortestPath || tier >= Constants.MIN_CONTRACT_TIER && tier <= maximumTier;
    }

    private ItemValuation outputValuation(RecipeOutput output) {
        return switch (output) {
            case ItemOutput item -> itemValues.getOrDefault(item.item(), ItemValuation.UNKNOWN);
            case FluidOutput fluid -> fluidValues.containsKey(fluid.fluid())
                    ? fluidValues.get(fluid.fluid()).valuation() : ItemValuation.UNKNOWN;
        };
    }

    private void inheritLowerTier() {
        if (inherited == null) return;
        inherited.fluidValues().forEach((fluid, lower) -> {
            var configured = inputs.fluids().overrides().get(fluid);
            if (includeConfiguredAnchors && configured != null && !withinTier(configured.value().techLevel())) return;
            FluidValue current = fluidValues.get(fluid);
            if (current != null && current.valuation().isConfigOverride() && !lower.valuation().isConfigOverride()) return;
            if (current != null && !lower.valuation().isConfigOverride()
                    && ValueMath.isCheaper(current.valuation().value(), lower.valuation().value())) return;
            if (current != null && lower.valuation().isConfigOverride()
                    && ValueMath.isUsable(current.valuation().calculatedCost())
                    && (!ValueMath.isUsable(lower.valuation().calculatedCost())
                    || ValueMath.isCheaper(current.valuation().calculatedCost(), lower.valuation().calculatedCost()))) {
                lower = new FluidValue(lower.valuation().withCalculatedCost(current.valuation().calculatedCost()),
                        lower.source(), lower.step());
            }
            fluidValues.put(fluid, lower);
        });
        inherited.itemValues().forEach((item, lower) -> {
            ItemValuation current = itemValues.get(item);
            if (current != null && current.isConfigOverride() && !lower.isConfigOverride()) return;
            if (current != null && !lower.isConfigOverride() && ValueMath.isCheaper(current.value(), lower.value())) return;
            ItemValuation carried = lower;
            if (current != null && current.isConfigOverride()
                    && current.calculatedCost() > 0
                    && (lower.calculatedCost() <= 0 || ValueMath.isCheaper(current.calculatedCost(), lower.calculatedCost()))) {
                carried = lower.withCalculatedCost(current.calculatedCost());
            }
            itemValues.put(item, carried);
            anchorSources.remove(item);
            sourceSteps.remove(item);
            var source = inherited.anchorSources().get(item);
            if (source != null) anchorSources.put(item, source);
            var step = inherited.sourceSteps().get(item);
            if (step != null) sourceSteps.put(item, step);
        });
    }

    private Set<Item> seedBlockAnchors() {
        Set<Item> worldgenAnchors = new HashSet<>();
        for (var block : inputs.blocks()) {
            CalculationCancellation.check();
            if (!withinTier(block.techLevel())) continue;
            Item blockItem = block.item();
            if (blockItem != Items.AIR) {
                worldgenAnchors.add(blockItem);
                ItemValuation existing = itemValues.get(blockItem);
                if (existing == null) {
                    itemValues.put(blockItem, new ItemValuation(block.value(), 0, block.techLevel(), false));
                    anchorSources.put(blockItem, block.source());
                } else if (existing.isConfigOverride()) {
                    itemValues.put(blockItem, existing.withCalculatedCost(block.value()));
                } else if (!shortestPath && ValueMath.isCheaper(block.value(), existing.value())) {
                    itemValues.put(blockItem, new ItemValuation(block.value(), 0, block.techLevel(), false));
                    anchorSources.put(blockItem, block.source());
                }
            }
            for (var drop : block.drops().entrySet()) {
                CalculationCancellation.check();
                Item item = drop.getKey();
                double value = drop.getValue();
                worldgenAnchors.add(item);
                ItemValuation existing = itemValues.get(item);
                if (existing == null) {
                    itemValues.put(item, new ItemValuation(value, 0, block.techLevel(), false));
                    anchorSources.put(item, new AnchorSource("block_drop", block.lootTableId().toString()));
                } else if (existing.isConfigOverride()) {
                    itemValues.put(item, existing.withCalculatedCost(value));
                } else if (!shortestPath && ValueMath.isCheaper(value, existing.value())) {
                    itemValues.put(item, new ItemValuation(value, 0, block.techLevel(), false));
                    anchorSources.put(item, new AnchorSource("block_drop", block.lootTableId().toString()));
                }
            }
        }
        return worldgenAnchors;
    }

    private void seedMobAnchors(Set<Item> worldgenAnchors) {
        var anchors = EntityDropEvaluator.anchorsAtTier(inputs.mobAnchorSources(), maximumTier);
        anchors.forEach((item, anchor) -> {
            ItemValuation candidate = anchor.valuation();
            if (!withinTier(candidate.techLevel())) return;
            ItemValuation existing = itemValues.get(item);
            if (existing == null) {
                itemValues.put(item, candidate);
                anchorSources.put(item, new AnchorSource("mob_loot", anchor.lootTableId().toString()));
                return;
            }

            boolean bulkFarmable = existing.isBulkFarmable() || candidate.isBulkFarmable();
            ItemValuation merged = existing;
            if (!worldgenAnchors.contains(item)) {
                if (existing.isConfigOverride()) {
                    merged = existing.withCalculatedCost(candidate.value());
                } else if (ValueMath.isCheaper(candidate.value(), existing.value())
                        || (ValueMath.isEquivalent(candidate.value(), existing.value()) && candidate.techLevel() < existing.techLevel())) {
                    merged = candidate;
                    anchorSources.put(item, new AnchorSource("mob_loot", anchor.lootTableId().toString()));
                }
            }
            itemValues.put(item, merged.withBulkFarmable(bulkFarmable));
        });
    }

    private void mergeRenewableValues(Map<Item, ItemValuation> candidates, Set<Item> anchors) {
        for (var entry : candidates.entrySet()) {
            CalculationCancellation.check();
            Item item = entry.getKey();
            ItemValuation candidate = entry.getValue();
            if (!withinTier(candidate.techLevel())) continue;
            ItemValuation existing = itemValues.get(item);
            ItemValuation merged = existing;
            if (existing == null) {
                merged = candidate;
                anchorSources.remove(item);
            } else if (existing.isConfigOverride()) {
                if (!candidate.isConfigOverride() && (existing.calculatedCost() <= 0
                        || ValueMath.isCheaper(candidate.value(), existing.calculatedCost()))) {
                    merged = existing.withCalculatedCost(candidate.value());
                }
            } else if (!anchors.contains(item) && (ValueMath.isCheaper(candidate.value(), existing.value())
                    || (ValueMath.isEquivalent(candidate.value(), existing.value()) && candidate.techLevel() < existing.techLevel()))) {
                merged = candidate;
                anchorSources.remove(item);
            }
            if (merged != existing) sourceSteps.remove(item);
            merged = merged.withBulkFarmable(true);
            if (!merged.equals(existing)) {
                itemValues.put(item, merged);
            }
        }
    }

    private void mergeTreeValues(Map<Item, TreeValue> candidates, Set<Item> anchors) {
        Map<Item, ItemValuation> values = new HashMap<>();
        candidates.forEach((item, candidate) -> values.put(item, candidate.valuation()));
        mergeRenewableValues(values, anchors);
    }

    private void recordNaturalCropSources(Map<Item, CropEvaluation> crops) {
        crops.entrySet().stream()
                .sorted(java.util.Comparator.comparing(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()).toString()))
                .forEach(entry -> {
                    if (!entry.getValue().hasWorldgenSource() || !withinTier(entry.getValue().techTier())) return;
                    AnchorSource source = new AnchorSource("crop", BuiltInRegistries.ITEM.getKey(entry.getKey()).toString());
                    anchorSources.putIfAbsent(entry.getKey(), source);
                    entry.getValue().harvestItems().forEach(item -> anchorSources.putIfAbsent(item, source));
                });
    }

    private int runManufacturingCostLoop(Map<Item, CropEvaluation> crops, Set<Item> renewableAnchors, Set<Item> worldgenAnchors) {
        Set<Item> bulkRenewableItems = new HashSet<>(crops.keySet());
        crops.values().forEach(crop -> bulkRenewableItems.addAll(crop.harvestItems()));
        inputs.trees().values().forEach(tree -> bulkRenewableItems.addAll(tree.outputs().keySet()));
        Set<ResourceLocation> seedRecipes = new HashSet<>();
        crops.values().forEach(crop -> seedRecipes.addAll(crop.seedRecipes()));
        inputs.valuationRecipes().stream().filter(this::isTreeSeedRecipe).forEach(recipe -> seedRecipes.add(recipe.id()));
        boolean changed = true;
        int iteration = 0;
        List<RecipeInput> recipes = inputs.valuationRecipes().stream()
                .filter(recipe -> withinTier(inputs.processing().properties(recipe).techTier()))
                .sorted(Comparator.comparing(recipe -> recipe.key().toString())).toList();
        while (changed && iteration < Constants.ENGINE_MAX_ITERATIONS) {
            CalculationCancellation.check();
            changed = updateManufacturingHarvests(worldgenAnchors);
            changed |= updateBucketFilling();
            iteration++;

            for (RecipeInput recipe : recipes) {
                CalculationCancellation.check();
                // Seed multiplication must not repeatedly discount an already valued growing cycle.
                if (seedRecipes.contains(recipe.id())) {
                    if (recipe.outputs().stream().allMatch(output -> outputValuation(output).value() > 0)) continue;
                }
                if (updateRecipeManufacturingCost(recipe, renewableAnchors, bulkRenewableItems)) {
                    changed = true;
                }
            }
        }
        return iteration;
    }

    private int runBaselineStages(Set<Item> renewableAnchors) {
        int iterations = runBaselineLoop(renewableAnchors);

        preservedBaselineItems = Set.copyOf(itemValues.keySet());
        preservedBaselineFluids = Set.copyOf(fluidValues.keySet());
        Set<Item> mobRoots = new HashSet<>();
        while (true) {
            CalculationCancellation.check();
            Set<Item> additions = BaselineMobAnchorResolver.select(inputs, itemValues, fluidValues);
            if (additions.isEmpty()) {
                // Structural reachability cannot guarantee a finite, usable price.
                // Keep a valid acquisition fallback if numerical valuation still cannot resolve it.
                var fallback = inputs.mobAnchors().entrySet().stream()
                        .filter(entry -> !inputs.excludedItems().contains(entry.getKey()))
                        .filter(entry -> !itemValues.getOrDefault(entry.getKey(), ItemValuation.UNKNOWN).isKnown())
                        .filter(entry -> BaselineMobAnchorResolver.isAcquisitionValue(entry.getValue().valuation()))
                        .min(Comparator.<Map.Entry<Item, EntityDropEvaluator.DropAnchor>>
                                comparingDouble(entry -> entry.getValue().valuation().value())
                                .thenComparing(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()).toString()));
                if (fallback.isEmpty()) return iterations;
                additions = Set.of(fallback.get().getKey());
            }
            for (Item item : additions) {
                CalculationCancellation.check();
                var anchor = inputs.mobAnchors().get(item);
                itemValues.put(item, anchor.valuation());
                AnchorSource source = new AnchorSource("mob_loot", anchor.lootTableId().toString());
                anchorSources.put(item, source);
                sourceSteps.put(item, new SourceStep(source.type(), source.detail(), 1, 0, List.of()));
                mobRoots.add(item);
            }
            Set<Item> fixed = new HashSet<>(preservedBaselineItems);
            fixed.addAll(mobRoots);
            fixedAnchors = Set.copyOf(fixed);

            // Recompute only the mob-dependent portion when an additional fallback is needed.
            itemValues.keySet().retainAll(fixedAnchors);
            anchorSources.keySet().retainAll(fixedAnchors);
            sourceSteps.keySet().retainAll(fixedAnchors);
            fluidValues.keySet().retainAll(preservedBaselineFluids);
            fixedFluidAnchors = preservedBaselineFluids;
            iterations += runBaselineLoop(renewableAnchors);
        }
    }

    private int runBaselineLoop(Set<Item> renewableAnchors) {
        List<RecipeInput> recipes = inputs.valuationRecipes().stream()
                .sorted(Comparator.comparing(recipe -> recipe.key().toString())).toList();
        int existingDepth = itemValues.values().stream().mapToInt(ItemValuation::depth).max().orElse(0);
        existingDepth = Math.max(existingDepth, fluidValues.values().stream()
                .mapToInt(value -> value.valuation().depth()).max().orElse(0));
        int longestAssembly = recipes.stream().filter(recipe -> recipe.assembly() != null)
                .mapToInt(recipe -> recipe.assembly().operations()).max().orElse(1);
        int maximumDepth = existingDepth + recipes.stream().mapToInt(recipe -> recipe.assembly() == null
                ? 1 : recipe.assembly().operations()).sum() + inputs.crops().size() + inputs.trees().size() + 1;
        int lastChangedDepth = existingDepth;
        // Finalize one depth layer at a time. A shallow route can cost more than an
        // earlier-discovered deep route; downstream prices must never retain that old discount.
        for (baselineDepth = 1; baselineDepth <= maximumDepth; baselineDepth++) {
            CalculationCancellation.check();
            ingredientValues = Map.copyOf(itemValues);
            ingredientFluids = Map.copyOf(fluidValues);
            boolean changed = updateBaselineHarvests();
            changed |= updateBucketFilling();
            for (RecipeInput recipe : recipes) {
                CalculationCancellation.check();
                changed |= updateRecipeManufacturingCost(recipe, renewableAnchors, Set.of());
            }
            // Later stages can depend on preserved items several steps deep, so
            // an empty shallow layer does not necessarily mean discovery is finished.
            if (changed) lastChangedDepth = Math.max(lastChangedDepth, baselineDepth);
            // An assembly can bridge several empty depth layers without exposing its workpiece.
            if (!changed && baselineDepth >= lastChangedDepth + longestAssembly) return baselineDepth;
        }
        return maximumDepth;
    }

    private boolean isTreeSeedRecipe(RecipeInput recipe) {
        if (recipe.outputs().size() != 1 || !(recipe.outputs().getFirst() instanceof ItemOutput output)
                || !recipe.fluidIngredients().isEmpty()) return false;
        var tree = inputs.trees().get(output.item());
        if (tree == null || recipe.ingredients().isEmpty()) return false;
        return recipe.ingredients().stream().allMatch(ingredient -> ingredient.alternatives().stream()
                .anyMatch(option -> option.item() != output.item() && tree.outputs().containsKey(option.item())));
    }

    private boolean canUpdateOutput(RecipeOutput output, Set<Item> renewableAnchors) {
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

    private boolean updateRecipeManufacturingCost(RecipeInput recipe, Set<Item> renewableAnchors, Set<Item> bulkRenewableItems) {
        if (recipe.outputs().stream().noneMatch(output -> canUpdateOutput(output, renewableAnchors))) return false;
        var properties = inputs.processing().properties(recipe);
        if (!withinTier(properties.techTier())) return false;

        var assembly = recipe.assembly();
        RecipeCost cost = assembly == null ? ordinaryCost(recipe) : assemblyCost(recipe, assembly);
        if (cost == null || !ValueMath.isUsable(cost.value())) return false;
        if (shortestPath && cost.depth() != baselineDepth) return false;
        // Every distinct final output gets one share, including outputs whose anchor stays fixed.
        double share = cost.value() / recipe.outputs().size();
        boolean changed = false;
        for (RecipeOutput output : recipe.outputs()) {
            CalculationCancellation.check();
            if (!canUpdateOutput(output, renewableAnchors)) continue;
            double value = share / output.units();
            if (!ValueMath.isUsable(value)) continue;
            boolean outputBulk = cost.bulk() || !shortestPath && output instanceof ItemOutput item
                    && bulkRenewableItems.contains(item.item());
            ItemValuation candidate = new ItemValuation(value, cost.depth(), Math.max(properties.techTier(), cost.tier()), outputBulk);
            SourceStep step = new SourceStep("recipe", recipe.id().toString(), output.amount(),
                    cost.markup(), cost.items(), cost.fluids(), recipe.outputs().size(),
                    new RecipeProcessing(recipe.route(), properties), cost.assembly());
            changed |= switch (output) {
                case ItemOutput item -> updateProductionValue(item.item(), candidate, step, itemValues.get(item.item()));
                case FluidOutput fluid -> updateFluidValue(fluid.fluid(), candidate, step);
            };
        }
        return changed;
    }

    private record RecipeCost(double value, int depth, int tier, boolean bulk, double markup,
                              List<IngredientUse> items, List<FluidUse> fluids, @Nullable AssemblyTrace assembly) {}

    private RecipeCost selectInputs(List<IngredientInput> items, List<FluidIngredientInput> fluids, int depthLimit) {
        if (depthLimit < 0) return null;
        double value = 0;
        int depth = 0;
        int tier = Constants.MIN_CONTRACT_TIER;
        boolean bulk = true;
        List<IngredientUse> selectedItems = new ArrayList<>();
        List<FluidUse> selectedFluids = new ArrayList<>();
        for (var ingredient : items) {
            CalculationCancellation.check();
            var selected = findCheapestIngredientCost(ingredient, selectedItems, depthLimit);
            if (selected == null) return null;
            value += selected.value();
            depth = Math.max(depth, selected.depth());
            tier = Math.max(tier, selected.techLevel());
            bulk &= selected.isBulkFarmable();
        }
        for (var ingredient : fluids) {
            CalculationCancellation.check();
            var selected = findCheapestFluidCost(ingredient, selectedFluids, depthLimit);
            if (selected == null) return null;
            value += selected.value();
            depth = Math.max(depth, selected.depth());
            tier = Math.max(tier, selected.techLevel());
            bulk &= selected.isBulkFarmable();
        }
        return new RecipeCost(value, depth, tier, bulk, 0, selectedItems, selectedFluids, null);
    }

    private RecipeCost ordinaryCost(RecipeInput recipe) {
        var selected = selectInputs(recipe.ingredients(), recipe.fluidIngredients(),
                shortestPath ? ingredientDepthLimit(recipe) : Integer.MAX_VALUE);
        if (selected == null) return null;
        var tax = inputs.processing().tax(recipe);
        return new RecipeCost(tax.calculateUnitValue(selected.value(), 1), selected.depth() + 1,
                selected.tier(), selected.bulk() && !inputs.processing().properties(recipe).isManual(),
                tax.totalPercentage(), selected.items(), selected.fluids(), null);
    }

    private RecipeCost assemblyCost(RecipeInput recipe, RecipeInput.Assembly assembly) {
        int operations = assembly.operations();
        var starter = selectInputs(assembly.starter(), List.of(), shortestPath ? baselineDepth - operations : Integer.MAX_VALUE);
        if (starter == null) return null;
        double value = starter.value();
        double consumedValue = value;
        int depth = starter.depth();
        int tier = starter.tier();
        boolean bulk = starter.bulk() && !inputs.processing().properties(recipe).isManual();
        List<IngredientUse> items = new ArrayList<>(starter.items());
        List<FluidUse> fluids = new ArrayList<>();
        List<AssemblyOperation> trace = new ArrayList<>();
        for (int operation = 0; operation < operations; operation++) {
            CalculationCancellation.check();
            int index = operation % assembly.steps().size();
            var step = assembly.steps().get(index);
            // Ingredients introduced late only need to be ready before their own operation.
            var added = selectInputs(step.ingredients(), step.fluids(),
                    shortestPath ? baselineDepth - (operations - operation) : Integer.MAX_VALUE);
            if (added == null) return null;
            double before = value + added.value();
            var tax = inputs.processing().tax(step);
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
                    new RecipeProcessing(step.route(), inputs.processing().properties(step)), tax.totalPercentage(),
                    before, value, added.items(), added.fluids()));
        }
        double markup = consumedValue > 0 ? (value / consumedValue - 1) * 100 : 0;
        return new RecipeCost(value, depth, tier, bulk, markup, items, fluids,
                new AssemblyTrace(assembly.loops(), assembly.steps().size(), trace));
    }

    private boolean usableIngredient(ItemValuation value, int depthLimit) {
        return ValueMath.isUsable(value.value()) && withinTier(value.techLevel())
                && (!shortestPath || value.depth() < baselineDepth && value.depth() <= depthLimit);
    }

    private int ingredientDepthLimit(RecipeInput recipe) {
        int limit = 0;
        for (var ingredient : recipe.ingredients()) {
            CalculationCancellation.check();
            int minimum = ingredient.alternatives().stream()
                    .map(option -> ingredientValues.getOrDefault(option.item(), ItemValuation.UNKNOWN))
                    .filter(value -> usableIngredient(value, Integer.MAX_VALUE))
                    .mapToInt(ItemValuation::depth).min().orElse(Integer.MAX_VALUE);
            limit = Math.max(limit, minimum);
        }
        for (var ingredient : recipe.fluidIngredients()) {
            CalculationCancellation.check();
            int minimum = ingredient.alternatives().stream()
                    .map(option -> ingredientFluids.get(option.fluid()))
                    .filter(java.util.Objects::nonNull).map(FluidValue::valuation)
                    .filter(value -> usableIngredient(value, Integer.MAX_VALUE))
                    .mapToInt(ItemValuation::depth).min().orElse(Integer.MAX_VALUE);
            limit = Math.max(limit, minimum);
        }
        return limit;
    }

    private ItemValuation findCheapestFluidCost(FluidIngredientInput ingredient, List<FluidUse> selectedFluids, int depthLimit) {
        ItemValuation cheapest = null;
        FluidUse selected = null;
        for (var option : ingredient.alternatives().stream()
                .sorted(Comparator.comparing(option -> BuiltInRegistries.FLUID.getKey(option.fluid()))).toList()) {
            FluidValue entry = ingredientFluids.get(option.fluid());
            if (entry == null || !usableIngredient(entry.valuation(), depthLimit)) continue;
            ItemValuation value = entry.valuation();
            double cost = value.value() * ((double) option.amount() / FluidType.BUCKET_VOLUME);
            if (!ValueMath.isUsable(cost)) continue;
            if (cheapest == null || ValueMath.isCheaper(cost, cheapest.value())) {
                cheapest = new ItemValuation(cost, value.depth(), value.techLevel(), value.isBulkFarmable());
                selected = new FluidUse(option.fluid(), option.amount(), cost,
                        shortestPath ? null : new ProductionPath(value, entry.step()));
            }
        }
        if (selected != null) selectedFluids.add(selected);
        return cheapest;
    }

    private boolean updateFluidValue(Fluid fluid, ItemValuation candidate, SourceStep step) {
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

    private boolean updateProductionValue(Item resultItem, ItemValuation candidate, SourceStep step,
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

    private boolean updateBucketFilling() {
        var settings = inputs.fluids();
        if (!withinTier(settings.fillingTier())) return false;
        ItemValuation bucket = ingredientValues.get(Items.BUCKET);
        if (bucket == null || !ValueMath.isUsable(bucket.value()) || !withinTier(bucket.techLevel())
                || shortestPath && bucket.depth() >= baselineDepth) return false;
        boolean changed = false;
        for (var entry : ingredientFluids.entrySet().stream()
                .sorted(Comparator.comparing(entry -> BuiltInRegistries.FLUID.getKey(entry.getKey()))).toList()) {
            Fluid fluid = entry.getKey();
            var properties = settings.discovery().fluids().get(fluid);
            if (properties == null || properties.bucket() == null) continue;
            Item output = properties.bucket();
            ItemValuation existing = itemValues.get(output);
            if (shortestPath && (preservedBaselineItems.contains(output)
                    || fixedAnchors.contains(output) && existing != null && !existing.isConfigOverride()
                    || existing != null && !existing.isConfigOverride() && existing.depth() < baselineDepth)) continue;
            ItemValuation fluidValue = entry.getValue().valuation();
            if (!usableIngredient(fluidValue, Integer.MAX_VALUE)) continue;
            double price = settings.fillingTax().calculateUnitValue(bucket.value() + fluidValue.value(), 1);
            if (!ValueMath.isUsable(price)) continue;
            int tier = Math.max(settings.fillingTier(), Math.max(bucket.techLevel(), fluidValue.techLevel()));
            ItemValuation candidate = new ItemValuation(price, Math.max(bucket.depth(), fluidValue.depth()) + 1, tier,
                    !settings.manualFilling() && bucket.isBulkFarmable() && fluidValue.isBulkFarmable());
            SourceStep bucketStep = sourceSteps.get(Items.BUCKET);
            ProductionPath path = shortestPath || bucketStep == null ? null : new ProductionPath(bucket, bucketStep);
            SourceStep step = new SourceStep("bucket_filling", BuiltInRegistries.FLUID.getKey(fluid).toString(), 1,
                    settings.fillingTax().totalPercentage(), List.of(new IngredientUse(Items.BUCKET, null, bucket.value(), path)),
                    List.of(new FluidUse(fluid, FluidType.BUCKET_VOLUME, fluidValue.value(),
                            shortestPath ? null : new ProductionPath(fluidValue, entry.getValue().step()))));
            changed |= updateProductionValue(output, candidate, step, existing);
        }
        return changed;
    }

    private ItemValuation findCheapestIngredientCost(IngredientInput ingredient, List<IngredientUse> selectedIngredients,
                                                    int depthLimit) {
        double cheapestValue = Double.MAX_VALUE;
        int bestDepth = 0;
        int bestTechLevel = 0;
        boolean bestIsBulkFarmable = false; // Assume worst case initially
        boolean resolved = false;
        Item selectedItem = null;
        Item selectedRemainder = null;
        ProductionPath selectedPath = null;
        var alternatives = ingredient.alternatives().stream()
                .sorted(Comparator.comparing(option -> BuiltInRegistries.ITEM.getKey(option.item()).toString())).toList();

        for (var option : alternatives) {
            CalculationCancellation.check();
            Item item = option.item();
            if (inputs.excludedItems().contains(item)) continue;
            ItemValuation valuation = ingredientValues.get(item);

            if (valuation != null && usableIngredient(valuation, depthLimit)) {
                double currentCost = valuation.value();
                int currentTechLevel = valuation.techLevel();

                // Remainders were captured from the ingredient stacks when the inputs were prepared.
                if (option.remainder() != null) {
                    Item remainderItem = option.remainder();
                    ItemValuation remainderValuation = ingredientValues.get(remainderItem);

                    if (remainderValuation != null && ValueMath.isUsable(remainderValuation.value())
                            && withinTier(remainderValuation.techLevel())) {
                        currentCost -= remainderValuation.value();
                        if (!shortestPath) currentTechLevel = Math.max(currentTechLevel, remainderValuation.techLevel());
                    }
                }

                if (!Double.isFinite(currentCost) || currentCost < 0) continue;
                currentCost *= ingredient.amount();
                if (!Double.isFinite(currentCost)) continue;

                if (!resolved || ValueMath.isCheaper(currentCost, cheapestValue)) {
                    cheapestValue = currentCost;
                    bestDepth = valuation.depth();
                    bestTechLevel = currentTechLevel;
                    bestIsBulkFarmable = valuation.isBulkFarmable();
                    resolved = true;
                    selectedItem = item;
                    selectedRemainder = option.remainder();
                    var step = sourceSteps.get(item);
                    selectedPath = shortestPath || step == null ? null : new ProductionPath(valuation, step);
                }
            }
        }

        if (resolved) selectedIngredients.add(new IngredientUse(selectedItem, selectedRemainder, cheapestValue, selectedPath, ingredient.amount()));
        return resolved ? new ItemValuation(cheapestValue, bestDepth, bestTechLevel, bestIsBulkFarmable) : null;
    }

    private static boolean prefersBaseline(ItemValuation candidate, ItemValuation existing) {
        return candidate.depth() < existing.depth()
                || candidate.depth() == existing.depth() && ValueMath.isCheaper(candidate.value(), existing.value());
    }

    private boolean updateManufacturingCost(Item item, ItemValuation candidate, SourceStep step) {
        if (inputs.excludedItems().contains(item) || !withinTier(candidate.techLevel()) || !ValueMath.isUsable(candidate.value())) return false;
        var configured = inputs.configuredAnchors().get(item);
        if (includeConfiguredAnchors && configured != null && !withinTier(configured.value().techLevel())) return false;
        ItemValuation existing = itemValues.get(item);
        if (existing != null && existing.isConfigOverride()) {
            if (existing.calculatedCost() > 0 && !ValueMath.isCheaper(candidate.value(), existing.calculatedCost())) return false;
            itemValues.put(item, existing.withCalculatedCost(candidate.value()));
            return true;
        }
        // An equal-cost route keeps the inherited path, including its original depth and source.
        if (existing != null && !ValueMath.isCheaper(candidate.value(), existing.value())) return false;
        itemValues.put(item, candidate);
        anchorSources.remove(item);
        sourceSteps.put(item, step);
        return true;
    }

    private boolean updateManufacturingHarvests(Set<Item> anchors) {
        boolean changed = false;
        for (Item seed : inputs.crops().keySet().stream().sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey)).toList()) {
            CalculationCancellation.check();
            var candidates = CropValuator.valueHarvests(Map.of(seed, inputs.crops().get(seed)), itemValues);
            changed |= mergeManufacturingHarvests(seed, "crop", candidates, anchors);
        }
        for (Item seed : inputs.trees().keySet().stream().sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey)).toList()) {
            CalculationCancellation.check();
            var candidates = TreeValuator.valueHarvests(Map.of(seed, inputs.trees().get(seed)), inputs.treeSettings(), itemValues);
            Map<Item, ItemValuation> values = new HashMap<>();
            candidates.forEach((item, value) -> values.put(item, value.valuation()));
            changed |= mergeManufacturingHarvests(seed, "tree", values, anchors);
        }
        return changed;
    }

    private boolean mergeManufacturingHarvests(Item seed, String source, Map<Item, ItemValuation> candidates, Set<Item> anchors) {
        ItemValuation seedValue = itemValues.get(seed);
        SourceStep seedStep = sourceSteps.get(seed);
        if (seedValue == null || seedStep == null || !withinTier(seedValue.techLevel())) return false;
        ProductionPath seedPath = new ProductionPath(seedValue, seedStep);
        SourceStep step = new SourceStep(source, BuiltInRegistries.ITEM.getKey(seed).toString(), 1, 0,
                List.of(new IngredientUse(seed, null, seedValue.value(), seedPath)));
        boolean changed = false;
        for (var entry : candidates.entrySet()) {
            CalculationCancellation.check();
            Item item = entry.getKey();
            if (item == seed) continue;
            ItemValuation existing = itemValues.get(item);
            if (anchors.contains(item) && existing != null && !existing.isConfigOverride()) continue;
            changed |= updateManufacturingCost(item, entry.getValue(), step);
        }
        return changed;
    }

    private static boolean sameBaselineRank(ItemValuation first, ItemValuation second) {
        return first.depth() == second.depth() && ValueMath.isEquivalent(first.value(), second.value());
    }

    private static boolean prefersStep(SourceStep candidate, SourceStep existing) {
        if (existing == null) return true;
        String candidateRoute = candidate.processing() == null ? "" : candidate.processing().route().id().toString();
        String existingRoute = existing.processing() == null ? "" : existing.processing().route().id().toString();
        int order = (candidate.source() + ":" + candidate.detail() + "@" + candidateRoute)
                .compareTo(existing.source() + ":" + existing.detail() + "@" + existingRoute);
        return order < 0 || order == 0 && !candidate.equals(existing);
    }

    private boolean updateBaselineHarvests() {
        boolean changed = false;
        for (Item seed : inputs.crops().keySet().stream().sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey)).toList()) {
            CalculationCancellation.check();
            var candidates = CropValuator.valueHarvests(Map.of(seed, inputs.crops().get(seed)), ingredientValues);
            changed |= mergeBaselineHarvests(seed, "crop", candidates);
        }
        for (Item seed : inputs.trees().keySet().stream().sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey)).toList()) {
            CalculationCancellation.check();
            var candidates = TreeValuator.valueHarvests(Map.of(seed, inputs.trees().get(seed)), inputs.treeSettings(), ingredientValues);
            Map<Item, ItemValuation> values = new HashMap<>();
            candidates.forEach((item, value) -> values.put(item, value.valuation()));
            changed |= mergeBaselineHarvests(seed, "tree", values);
        }
        return changed;
    }

    private boolean mergeBaselineHarvests(Item seed, String source, Map<Item, ItemValuation> candidates) {
        boolean changed = false;
        for (var entry : candidates.entrySet()) {
            CalculationCancellation.check();
            Item item = entry.getKey();
            if (item == seed || fixedAnchors.contains(item) || inputs.excludedItems().contains(item)) continue;
            ItemValuation candidate = entry.getValue();
            ItemValuation existing = itemValues.get(item);
            if (candidate.depth() > baselineDepth || existing != null && existing.depth() < baselineDepth) continue;
            SourceStep step = new SourceStep(source, BuiltInRegistries.ITEM.getKey(seed).toString(), 1, 0,
                    List.of(new IngredientUse(seed, null, itemValues.get(seed).value())));
            if (existing == null || prefersBaseline(candidate, existing)
                    || sameBaselineRank(candidate, existing) && prefersStep(step, sourceSteps.get(item))) {
                itemValues.put(item, candidate);
                anchorSources.remove(item);
                sourceSteps.put(item, step);
                changed = true;
            }
        }
        return changed;
    }

}
