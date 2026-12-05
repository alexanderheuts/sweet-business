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
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;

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
                RecipeAdapter.Contents contents = null;
                for (var adapter : adapters) {
                    var supported = adapter.read(holder, registries);
                    if (supported.isPresent()) {
                        contents = supported.get();
                        break;
                    }
                }
                if (contents == null) {
                    var recipe = holder.value();
                    var output = recipe.getResultItem(registries);
                    if (output.isEmpty()) return null;
                    var items = recipe.getIngredients().stream().filter(ingredient -> !ingredient.isEmpty())
                            .map(ingredient -> new SizedIngredient(ingredient, 1)).toList();
                    contents = new RecipeAdapter.Contents(items, List.of(), output, FluidStack.EMPTY);
                }
                boolean itemOutput = !contents.itemOutput().isEmpty();
                boolean fluidOutput = !contents.fluidOutput().isEmpty();
                if (itemOutput == fluidOutput) {
                    throw new IllegalArgumentException("Exactly one item or fluid output is supported");
                }
                RecipeOutput output;
                if (itemOutput) {
                    output = new ItemOutput(contents.itemOutput().getItem(), contents.itemOutput().getCount());
                } else {
                    if (!contents.fluidOutput().getComponentsPatch().isEmpty()) {
                        throw new IllegalArgumentException("Component-sensitive fluid outputs are not supported");
                    }
                    output = new FluidOutput(contents.fluidOutput().getFluid(), contents.fluidOutput().getAmount());
                }
                List<IngredientInput> items = new ArrayList<>();
                for (var ingredient : contents.items()) {
                    List<IngredientOption> alternatives = new ArrayList<>();
                    for (var stack : ingredient.ingredient().getItems()) {
                        if (stack.isEmpty()) continue;
                        Item remainder = stack.hasCraftingRemainingItem() ? stack.getCraftingRemainingItem().getItem() : null;
                        alternatives.add(new IngredientOption(stack.getItem(), remainder));
                    }
                    items.add(new IngredientInput(alternatives, ingredient.count()));
                }
                List<FluidIngredientInput> fluids = new ArrayList<>();
                for (var ingredient : contents.fluids()) {
                    if (!ingredient.ingredient().isSimple()) {
                        throw new IllegalArgumentException("Component-sensitive fluid ingredients are not supported");
                    }
                    List<FluidOption> alternatives = new ArrayList<>();
                    for (var stack : ingredient.getFluids()) {
                        if (!stack.isEmpty()) alternatives.add(new FluidOption(stack.getFluid(), stack.getAmount()));
                    }
                    fluids.add(new FluidIngredientInput(alternatives));
                }
                recipes.add(new RecipeInput(holder.id(), holder.value().getType(), output, items, fluids));
            } catch (RuntimeException | LinkageError exception) {
                // Never fall back to item-only capture after a fluid adapter fails.
                failures.put(holder.id(), exception.getClass().getName() + ": " + exception.getMessage());
            }
            return null;
        })).thenApply(ignored -> new DiscoveryResult(recipes, failures));
    }
}
