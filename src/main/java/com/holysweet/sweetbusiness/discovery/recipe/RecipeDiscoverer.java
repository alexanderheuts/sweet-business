package com.holysweet.sweetbusiness.discovery.recipe;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidIngredientInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidOption;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.IngredientInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.IngredientOption;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.RecipeOutput;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class RecipeDiscoverer {

    private RecipeDiscoverer() {}

    public record DiscoveryResult(List<RecipeInput> recipes, Map<ResourceLocation, String> failures, Set<Item> excludedItems) {
        public DiscoveryResult {
            recipes = List.copyOf(recipes);
            excludedItems = Set.copyOf(excludedItems);
            failures = Map.copyOf(failures);
        }
    }

    public static CompletableFuture<DiscoveryResult> discover(RecipeManager manager, HolderLookup.Provider registries,
                                           List<RecipeAdapter> adapters, DiscoveryWork work) {
        List<RecipeInput> recipes = new ArrayList<>();
        Map<ResourceLocation, String> failures = new HashMap<>();
        Set<Item> excludedItems = new HashSet<>();
        return work.forEach(manager.getRecipes(), holder -> work.submit("recipe", holder.id().toString(), () -> {
            try {
                for (var adapter : adapters) excludedItems.addAll(adapter.excludedItems(holder));
                captureRecipes(holder, registries, adapters, recipes, failures);
            } catch (RuntimeException | LinkageError exception) {
                // Never fall back to item-only capture after a fluid adapter fails.
                failures.put(holder.id(), exception.getClass().getName() + ": " + exception.getMessage());
            }
            return null;
        })).thenCompose(ignored -> {
            List<RecipeInput> usable = new ArrayList<>();
            return work.forEach(recipes, recipe -> work.submit("recipe", "exclude transitional items: " + recipe.key(), () -> {
                try {
                    usable.add(excludeItems(recipe, excludedItems));
                } catch (IllegalArgumentException exception) {
                    failures.merge(recipe.id(), exception.getMessage(), (first, next) -> first + "; " + next);
                }
                return null;
            })).thenApply(done -> new DiscoveryResult(usable, failures, excludedItems));
        });
    }

    private static RecipeInput excludeItems(RecipeInput recipe, Set<Item> excluded) {
        if (excluded.isEmpty()) return recipe;
        if (recipe.outputs().stream().anyMatch(output -> output instanceof ItemOutput item && excluded.contains(item.item()))) {
            throw new IllegalArgumentException("Transitional assembly items are not standalone production outputs");
        }
        var assembly = recipe.assembly();
        if (assembly != null) {
            assembly = new RecipeInput.Assembly(assembly.loops(), excludeIngredients(assembly.starter(), excluded),
                    assembly.steps().stream().map(step -> new RecipeInput.AssemblyStep(step.id(), step.type(), step.route(),
                            excludeIngredients(step.ingredients(), excluded), step.fluids())).toList());
        }
        return new RecipeInput(recipe.id(), recipe.type(), recipe.outputs(), excludeIngredients(recipe.ingredients(), excluded),
                recipe.fluidIngredients(), recipe.route(), assembly);
    }

    private static List<IngredientInput> excludeIngredients(List<IngredientInput> ingredients, Set<Item> excluded) {
        return ingredients.stream().map(ingredient -> {
            var alternatives = ingredient.alternatives().stream().filter(option -> !excluded.contains(option.item())).toList();
            if (alternatives.isEmpty()) throw new IllegalArgumentException("Ingredient has no non-transitional alternatives");
            return new IngredientInput(alternatives, ingredient.amount());
        }).toList();
    }

    private static void captureRecipes(RecipeHolder<?> holder, HolderLookup.Provider registries,
                                       List<RecipeAdapter> adapters, List<RecipeInput> recipes,
                                       Map<ResourceLocation, String> failures) {
        List<RecipeAdapter.Contents> routes = null;
        for (var adapter : adapters) {
            var supported = adapter.read(holder, registries);
            if (supported.isPresent()) {
                routes = supported.get();
                break;
            }
        }
        if (routes == null) {
            var output = holder.value().getResultItem(registries);
            if (output.isEmpty()) return;
            var items = holder.value().getIngredients().stream().filter(ingredient -> !ingredient.isEmpty())
                    .map(ingredient -> new SizedIngredient(ingredient, 1)).toList();
            routes = List.of(RecipeAdapter.direct(items, List.of(),
                    List.of(new RecipeAdapter.ItemResult(output, 1)), List.of()));
        }
        for (var contents : routes) {
            try {
                List<RecipeOutput> outputs = captureOutputs(contents);
                if (outputs.isEmpty()) continue;
                var starter = captureItems(contents.items());
                var items = new ArrayList<>(starter);
                var fluids = new ArrayList<>(captureFluids(contents.fluids()));
                RecipeInput.Assembly assembly = null;
                if (contents.sequence() != null) {
                    var sequence = contents.sequence();
                    var steps = sequence.steps().stream().map(step -> new RecipeInput.AssemblyStep(
                            step.id(), step.type(), step.route(), captureItems(step.items(), step.reusableItems()), captureFluids(step.fluids()))).toList();
                    assembly = new RecipeInput.Assembly(sequence.loops(), starter, steps);
                    // Flatten dependencies for reachability only; valuation executes the ordered steps.
                    steps.forEach(step -> {
                        items.addAll(step.ingredients());
                        fluids.addAll(step.fluids());
                    });
                }
                recipes.add(new RecipeInput(holder.id(), holder.value().getType(), outputs,
                        items, fluids, contents.route(), assembly));
            } catch (RuntimeException | LinkageError exception) {
                failures.merge(holder.id(), contents.route().id() + ": " + exception.getClass().getName()
                        + ": " + exception.getMessage(), (first, next) -> first + "; " + next);
            }
        }
    }

    private static List<RecipeOutput> captureOutputs(RecipeAdapter.Contents contents) {
        List<RecipeOutput> outputs = new ArrayList<>();
        for (var result : contents.itemOutputs()) {
            var stack = result.stack();
            if (!stack.isEmpty() && result.chance() > 0) {
                outputs.add(new ItemOutput(stack.getItem(), stack.getCount() * result.chance()));
            }
        }
        for (var stack : contents.fluidOutputs()) {
            if (stack.isEmpty()) continue;
            if (!stack.getComponentsPatch().isEmpty()) {
                throw new IllegalArgumentException("Component-sensitive fluid outputs are not supported");
            }
            outputs.add(new FluidOutput(stack.getFluid(), stack.getAmount()));
        }
        return outputs;
    }

    private static List<IngredientInput> captureItems(List<SizedIngredient> ingredients) {
        return captureItems(ingredients, Set.of());
    }

    private static List<IngredientInput> captureItems(List<SizedIngredient> ingredients, Set<Item> reusableItems) {
        List<IngredientInput> items = new ArrayList<>();
        for (var ingredient : ingredients) {
            List<IngredientOption> alternatives = new ArrayList<>();
            for (var stack : ingredient.ingredient().getItems()) {
                if (stack.isEmpty()) continue;
                Item remainder = reusableItems.contains(stack.getItem()) ? stack.getItem()
                        : stack.hasCraftingRemainingItem() ? stack.getCraftingRemainingItem().getItem() : null;
                alternatives.add(new IngredientOption(stack.getItem(), remainder));
            }
            items.add(new IngredientInput(alternatives, ingredient.count()));
        }
        return items;
    }

    private static List<FluidIngredientInput> captureFluids(List<SizedFluidIngredient> ingredients) {
        List<FluidIngredientInput> fluids = new ArrayList<>();
        for (var ingredient : ingredients) {
            if (!ingredient.ingredient().isSimple()) {
                throw new IllegalArgumentException("Component-sensitive fluid ingredients are not supported");
            }
            List<FluidOption> alternatives = new ArrayList<>();
            for (var stack : ingredient.getFluids()) {
                if (!stack.isEmpty()) alternatives.add(new FluidOption(stack.getFluid(), stack.getAmount()));
            }
            fluids.add(new FluidIngredientInput(alternatives));
        }
        return fluids;
    }

}
