package com.holysweet.sweetbusiness.evaluation.recipe;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidResource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemResource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.RecipeResource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeKey;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class UnresolvedImpactEvaluator {

    private UnresolvedImpactEvaluator() {}

    public record BlockedRecipe(Set<RecipeResource> outputs, Set<RecipeResource> ingredients) {
        public BlockedRecipe {
            outputs = Set.copyOf(outputs);
            ingredients = Set.copyOf(ingredients);
        }
    }

    public record ResourceImpact(RecipeResource resource, boolean hasProductionRecipe,
                                 int directBlockedRecipes, int downstreamAffectedItems, int downstreamAffectedFluids) {}

    public static List<ResourceImpact> evaluate(Map<RecipeKey, BlockedRecipe> recipes, Set<RecipeResource> outputs) {
        Map<RecipeResource, Set<RecipeKey>> dependents = new HashMap<>();
        recipes.forEach((id, recipe) -> recipe.ingredients().forEach(resource ->
                dependents.computeIfAbsent(resource, ignored -> new HashSet<>()).add(id)));
        List<ResourceImpact> impacts = new ArrayList<>();
        dependents.forEach((candidate, direct) -> {
            Set<RecipeResource> visited = new HashSet<>();
            ArrayDeque<RecipeResource> pending = new ArrayDeque<>();
            visited.add(candidate);
            pending.add(candidate);
            while (!pending.isEmpty()) {
                for (var id : dependents.getOrDefault(pending.removeFirst(), Set.of())) {
                    for (var output : recipes.get(id).outputs()) {
                        if (visited.add(output)) pending.addLast(output);
                    }
                }
            }
            visited.remove(candidate);
            int items = (int) visited.stream().filter(ItemResource.class::isInstance).count();
            int fluids = visited.size() - items;
            impacts.add(new ResourceImpact(candidate, outputs.contains(candidate),
                    (int) direct.stream().map(RecipeKey::recipe).distinct().count(), items, fluids));
        });
        impacts.sort(Comparator.comparingInt((ResourceImpact impact) ->
                        impact.downstreamAffectedItems() + impact.downstreamAffectedFluids()).reversed()
                .thenComparing(impact -> resourceId(impact.resource()).toString())
                .thenComparing(impact -> impact.resource() instanceof FluidResource));
        return List.copyOf(impacts);
    }

    public static ResourceLocation resourceId(RecipeResource resource) {
        return switch (resource) {
            case ItemResource item -> BuiltInRegistries.ITEM.getKey(item.item());
            case FluidResource fluid -> BuiltInRegistries.FLUID.getKey(fluid.fluid());
        };
    }
}