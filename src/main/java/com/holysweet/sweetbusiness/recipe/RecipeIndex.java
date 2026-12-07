package com.holysweet.sweetbusiness.recipe;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeKey;
import com.holysweet.sweetbusiness.progression.CraftableSetCalculator.RecipeRequirements;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class RecipeIndex {

    private static volatile RecipeIndex instance = new RecipeIndex(Map.of(), Map.of());

    private final Map<ResourceLocation, Set<RecipeKey>> recipesByIngredient;

    private final Map<RecipeKey, RecipeRequirements> requirements;

    private RecipeIndex(Map<ResourceLocation, Set<RecipeKey>> recipesByIngredient,
                        Map<RecipeKey, RecipeRequirements> requirements) {
        this.requirements = Map.copyOf(requirements);
        Map<ResourceLocation, Set<RecipeKey>> snapshot = new HashMap<>();
        recipesByIngredient.forEach((itemId, recipeIds) -> snapshot.put(itemId, Set.copyOf(recipeIds)));
        this.recipesByIngredient = Map.copyOf(snapshot);
    }

    public static RecipeIndex getInstance() {
        return instance;
    }

    public Set<RecipeKey> getRecipesUsing(ResourceLocation itemId) {
        return recipesByIngredient.getOrDefault(itemId, Set.of());
    }

    public Optional<RecipeRequirements> getRequirements(RecipeKey recipeId) {
        return Optional.ofNullable(requirements.get(recipeId));
    }

    public static CompletableFuture<RecipeIndex> prepare(List<RecipeInput> recipes, DiscoveryWork work) {
        Map<ResourceLocation, Set<RecipeKey>> byIngredient = new HashMap<>();
        Map<RecipeKey, RecipeRequirements> requirements = new HashMap<>();
        return work.forEach(recipes, recipe -> work.submit("recipe", recipe.id().toString(), () -> {
            var rule = readRequirements(recipe);
            rule.ifPresent(value -> {
                requirements.put(recipe.key(), value);
                value.ingredients().forEach(slot -> slot.forEach(item ->
                        byIngredient.computeIfAbsent(item, ignored -> new HashSet<>()).add(recipe.key())));
            });
            return null;
        })).thenApply(ignored -> new RecipeIndex(byIngredient, requirements));
    }

    public static void publish(RecipeIndex index) {
        instance = index;
    }

    private static Optional<RecipeRequirements> readRequirements(RecipeInput recipe) {
        Set<ResourceLocation> outputs = new HashSet<>();
        recipe.outputs().forEach(output -> {
            if (output instanceof ItemOutput item) outputs.add(BuiltInRegistries.ITEM.getKey(item.item()));
        });
        if (outputs.isEmpty()) return Optional.empty();
        List<Set<ResourceLocation>> ingredients = new ArrayList<>();
        // Progression currently tracks items; fluid requirements remain valuation inputs only.
        for (var ingredient : recipe.ingredients()) {
            Set<ResourceLocation> alternatives = new HashSet<>();
            ingredient.alternatives().forEach(option -> alternatives.add(BuiltInRegistries.ITEM.getKey(option.item())));
            if (alternatives.isEmpty()) return Optional.empty();
            ingredients.add(alternatives);
        }
        if (ingredients.isEmpty()) return Optional.empty();
        return Optional.of(new RecipeRequirements(outputs, ingredients));
    }

    public static void clear() {
        instance = new RecipeIndex(Map.of(), Map.of());
    }
}
