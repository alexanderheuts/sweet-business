package com.holysweet.sweetbusiness.valuation.recipe;

import com.holysweet.sweetbusiness.valuation.EconomyInputs;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.ValueMath;
import com.holysweet.sweetbusiness.valuation.entity.EntityDropEvaluator.DropAnchor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Selects acquisition roots without assigning prices or assuming that a recipe is obtainable. */
public final class BaselineMobAnchorResolver {

    private BaselineMobAnchorResolver() {}

    public static Set<Item> select(EconomyInputs inputs, Map<Item, ItemValuation> knownValues, Set<Fluid> availableFluids) {
        List<Item> candidates = inputs.mobAnchors().entrySet().stream()
                .filter(entry -> !knownValues.getOrDefault(entry.getKey(), ItemValuation.UNKNOWN).isKnown())
                .filter(entry -> isAcquisitionValue(entry.getValue().valuation()))
                // In a cycle with interchangeable roots, try removing the more expensive acquisition first.
                .sorted(Comparator.<Map.Entry<Item, DropAnchor>>comparingDouble(entry -> entry.getValue().valuation().value()).reversed()
                        .thenComparing(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()).toString()))
                .map(Map.Entry::getKey).toList();
        if (candidates.isEmpty()) return Set.of();

        Reachability graph = new Reachability(inputs, knownValues, availableFluids);
        Set<Item> roots = new HashSet<>(candidates);
        Set<Item> available = new HashSet<>();
        knownValues.forEach((item, value) -> {
            if (isAcquisitionValue(value)) available.add(item);
        });
        for (Item item : candidates) {
            roots.remove(item);
            if (!graph.canProduce(item, available, roots, inputs)) roots.add(item);
        }
        return Set.copyOf(roots);
    }

    public static boolean isAcquisitionValue(ItemValuation value) {
        return ValueMath.isUsable(value.value());
    }

    private static final class Reachability {
        private final List<Item> outputs = new ArrayList<>();
        private final List<Integer> requiredSlots = new ArrayList<>();
        private final List<Integer> slotRecipes = new ArrayList<>();
        private final Map<Item, List<Integer>> slotsUsingItem = new HashMap<>();

        private Reachability(EconomyInputs inputs, Map<Item, ItemValuation> knownValues, Set<Fluid> availableFluids) {
            inputs.recipes().forEach(recipe -> {
                if (recipe.outputCount() <= 0 || recipe.ingredients().isEmpty()) return;
                List<Set<Item>> ingredients = recipe.ingredients().stream().map(ingredient -> {
                    Set<Item> alternatives = new HashSet<>();
                    ingredient.alternatives().forEach(option -> {
                        if (option.item() != Items.AIR) alternatives.add(option.item());
                    });
                    return alternatives;
                }).toList();
                addProduction(recipe.output(), ingredients, knownValues);
            });
            inputs.crops().forEach((seed, crop) -> {
                if (!crop.hasWorldgenSource()) {
                    crop.harvestItems().forEach(item -> addGrowth(seed, item, knownValues));
                }
            });
            inputs.trees().forEach((seed, tree) -> {
                if (!tree.hasWorldgenSource()) {
                    tree.outputs().keySet().forEach(item -> addGrowth(seed, item, knownValues));
                }
            });
            availableFluids.forEach(fluid -> {
                var properties = inputs.fluids().discovery().fluids().get(fluid);
                if (properties != null && properties.bucket() != null) {
                    addProduction(properties.bucket(), List.of(Set.of(Items.BUCKET)), knownValues);
                }
            });
        }

        private void addGrowth(Item seed, Item output, Map<Item, ItemValuation> knownValues) {
            if (seed != output) addProduction(output, List.of(Set.of(seed)), knownValues);
        }

        private void addProduction(Item output, List<Set<Item>> ingredients, Map<Item, ItemValuation> knownValues) {
            // Known zero-valued items remain known, but cannot satisfy an ingredient slot.
            if (knownValues.getOrDefault(output, ItemValuation.UNKNOWN).isKnown()) return;
            int recipe = outputs.size();
            outputs.add(output);
            requiredSlots.add(ingredients.size());
            for (Set<Item> alternatives : ingredients) {
                int slot = slotRecipes.size();
                slotRecipes.add(recipe);
                alternatives.forEach(item -> slotsUsingItem.computeIfAbsent(item, ignored -> new ArrayList<>()).add(slot));
            }
        }

        private boolean canProduce(Item target, Set<Item> available, Set<Item> roots, EconomyInputs inputs) {
            Set<Item> reached = new HashSet<>(available);
            roots.forEach(item -> {
                if (isAcquisitionValue(inputs.mobAnchors().get(item).valuation())) reached.add(item);
            });
            ArrayDeque<Item> queue = new ArrayDeque<>(reached);
            int[] remaining = requiredSlots.stream().mapToInt(Integer::intValue).toArray();
            boolean[] satisfied = new boolean[slotRecipes.size()];
            while (!queue.isEmpty()) {
                Item item = queue.removeFirst();
                if (item == target) return true;
                for (int slot : slotsUsingItem.getOrDefault(item, List.of())) {
                    if (satisfied[slot]) continue;
                    satisfied[slot] = true;
                    int recipe = slotRecipes.get(slot);
                    if (--remaining[recipe] == 0 && reached.add(outputs.get(recipe))) {
                        queue.addLast(outputs.get(recipe));
                    }
                }
            }
            return false;
        }
    }
}
