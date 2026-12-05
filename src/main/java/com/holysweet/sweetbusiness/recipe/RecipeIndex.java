package com.holysweet.sweetbusiness.recipe;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.progression.CraftableSetCalculator.RecipeRequirements;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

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

    private final Map<ResourceLocation, Set<ResourceLocation>> recipesByIngredient;

    private final Map<ResourceLocation, RecipeRequirements> requirements;

    private RecipeIndex(Map<ResourceLocation, Set<ResourceLocation>> recipesByIngredient,
                        Map<ResourceLocation, RecipeRequirements> requirements) {
        this.requirements = Map.copyOf(requirements);
        Map<ResourceLocation, Set<ResourceLocation>> snapshot = new HashMap<>();
        recipesByIngredient.forEach((itemId, recipeIds) -> snapshot.put(itemId, Set.copyOf(recipeIds)));
        this.recipesByIngredient = Map.copyOf(snapshot);
    }

    public static RecipeIndex getInstance() {
        return instance;
    }

    public Set<ResourceLocation> getRecipesUsing(ResourceLocation itemId) {
        return recipesByIngredient.getOrDefault(itemId, Set.of());
    }

    public Optional<RecipeRequirements> getRequirements(ResourceLocation recipeId) {
        return Optional.ofNullable(requirements.get(recipeId));
    }

    public static CompletableFuture<RecipeIndex> prepare(MinecraftServer server, DiscoveryWork work) {
        Map<ResourceLocation, Set<ResourceLocation>> byIngredient = new HashMap<>();
        Map<ResourceLocation, RecipeRequirements> requirements = new HashMap<>();
        return work.forEach(server.getRecipeManager().getRecipes(), holder -> work.submit("recipe", holder.id().toString(), () -> {
            var rule = readRequirements(server, holder);
            rule.ifPresent(value -> {
                requirements.put(holder.id(), value);
                value.ingredients().forEach(slot -> slot.forEach(item ->
                        byIngredient.computeIfAbsent(item, ignored -> new HashSet<>()).add(holder.id())));
            });
            return null;
        })).thenApply(ignored -> new RecipeIndex(byIngredient, requirements));
    }

    public static void publish(RecipeIndex index) {
        instance = index;
    }

    private static Optional<RecipeRequirements> readRequirements(MinecraftServer server, RecipeHolder<?> holder) {
        ItemStack output = holder.value().getResultItem(server.registryAccess());
        if (output.isEmpty()) return Optional.empty();
        List<Set<ResourceLocation>> ingredients = new ArrayList<>();
        for (Ingredient ingredient : holder.value().getIngredients()) {
            if (ingredient.isEmpty()) continue;
            if (ingredient.hasNoItems()) return Optional.empty();
            Set<ResourceLocation> alternatives = new HashSet<>();
            for (ItemStack stack : ingredient.getItems()) {
                if (!stack.isEmpty()) alternatives.add(BuiltInRegistries.ITEM.getKey(stack.getItem()));
            }
            if (alternatives.isEmpty()) return Optional.empty();
            ingredients.add(alternatives);
        }
        if (ingredients.isEmpty()) return Optional.empty();
        return Optional.of(new RecipeRequirements(BuiltInRegistries.ITEM.getKey(output.getItem()), ingredients));
    }

    public static void clear() {
        instance = new RecipeIndex(Map.of(), Map.of());
    }
}
