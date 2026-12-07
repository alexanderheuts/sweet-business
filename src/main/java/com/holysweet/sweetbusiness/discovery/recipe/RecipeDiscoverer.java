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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class RecipeDiscoverer {

    private RecipeDiscoverer() {}

    public record DiscoveryResult(List<RecipeInput> recipes, Map<ResourceLocation, String> failures) {
        public DiscoveryResult {
            recipes = List.copyOf(recipes);
            failures = Map.copyOf(failures);
        }
    }

    public static CompletableFuture<DiscoveryResult> discover(RecipeManager manager, HolderLookup.Provider registries,
                                           List<RecipeAdapter> adapters, DiscoveryWork work) {
        List<RecipeInput> recipes = new ArrayList<>();
        Map<ResourceLocation, String> failures = new HashMap<>();
        return work.forEach(manager.getRecipes(), holder -> work.submit("recipe", holder.id().toString(), () -> {
            try {
                captureRecipes(holder, registries, adapters, recipes, failures);
            } catch (RuntimeException | LinkageError exception) {
                // Never fall back to item-only capture after a fluid adapter fails.
                failures.put(holder.id(), exception.getClass().getName() + ": " + exception.getMessage());
            }
            return null;
        })).thenApply(ignored -> new DiscoveryResult(recipes, failures));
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
                recipes.add(new RecipeInput(holder.id(), holder.value().getType(), outputs,
                        captureItems(contents.items()), captureFluids(contents.fluids()), contents.route()));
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
        List<IngredientInput> items = new ArrayList<>();
        for (var ingredient : ingredients) {
            List<IngredientOption> alternatives = new ArrayList<>();
            for (var stack : ingredient.ingredient().getItems()) {
                if (stack.isEmpty()) continue;
                Item remainder = stack.hasCraftingRemainingItem() ? stack.getCraftingRemainingItem().getItem() : null;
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
