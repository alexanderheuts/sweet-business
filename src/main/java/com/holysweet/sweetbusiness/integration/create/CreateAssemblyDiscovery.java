package com.holysweet.sweetbusiness.integration.create;

import com.holysweet.sweetbusiness.discovery.recipe.ProcessingRoute;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeAdapter;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.kinetics.deployer.DeployerApplicationRecipe;
import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

final class CreateAssemblyDiscovery {

    private CreateAssemblyDiscovery() {}

    static RecipeAdapter.Contents read(ResourceLocation id, SequencedAssemblyRecipe assembly) {
        if (assembly.getLoops() <= 0 || assembly.getSequence().isEmpty() || assembly.getTransitionalItem().isEmpty()) {
            throw new IllegalArgumentException("Assembly needs a starter, transitional item, sequence and positive loops");
        }
        double weight = assembly.resultPool.stream().mapToDouble(ProcessingOutput::getChance).sum();
        if (!Double.isFinite(weight) || weight <= 0 || assembly.resultPool.stream()
                .anyMatch(result -> !Float.isFinite(result.getChance()) || result.getChance() < 0)) {
            throw new IllegalArgumentException("Assembly result weights must be finite, nonnegative and total above zero");
        }
        // Create identifies the first result as the intended product; the rest are failed attempts.
        // Their weights still reduce success probability, but they are not production routes.
        var result = assembly.resultPool.getFirst();
        if (result.getStack().isEmpty() || result.getChance() <= 0) {
            throw new IllegalArgumentException("Assembly must have a positive-yield intended result");
        }
        var outputs = List.of(new RecipeAdapter.ItemResult(result.getStack(), result.getChance() / weight));
        List<RecipeAdapter.Step> steps = new ArrayList<>();
        for (var entry : assembly.getSequence()) {
            var recipe = entry.getRecipe();
            // Subclasses can change consumption in custom code. Do not silently guess their rules.
            Class<?> type = recipe.getClass();
            boolean deploying = type == DeployerApplicationRecipe.class;
            if (!deploying && type != PressingRecipe.class && type != CuttingRecipe.class && type != FillingRecipe.class) {
                throw new IllegalArgumentException("Unsupported assembly step consumption: " + type.getName());
            }
            int expectedItems = deploying ? 2 : 1;
            int expectedFluids = type == FillingRecipe.class ? 1 : 0;
            if (!entry.getAsAssemblyRecipe().supportsAssembly() || recipe.getIngredients().size() != expectedItems
                    || recipe.getFluidIngredients().size() != expectedFluids
                    || recipe.getRollableResults().size() != 1 || !recipe.getFluidResults().isEmpty()) {
                throw new IllegalArgumentException("Unsupported assembly step inputs or byproducts at step " + (steps.size() + 1));
            }
            // Slot zero is the progressing workpiece; it is not consumed again at every step.
            var items = recipe.getIngredients().subList(1, expectedItems).stream()
                    .map(ingredient -> new SizedIngredient(ingredient, 1)).toList();
            boolean keepItems = deploying && ((DeployerApplicationRecipe) recipe).shouldKeepHeldItem();
            Set<Item> reusableItems = items.stream().flatMap(ingredient -> Arrays.stream(ingredient.ingredient().getItems()))
                    .filter(stack -> keepItems || stack.getMaxDamage() > 0).map(ItemStack::getItem).collect(Collectors.toSet());
            var stepId = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "/step/" + (steps.size() + 1));
            steps.add(new RecipeAdapter.Step(stepId, recipe.getType(), route(recipe.getRequiredHeat().name()),
                    items, recipe.getFluidIngredients(), reusableItems));
        }
        return new RecipeAdapter.Contents(List.of(new SizedIngredient(assembly.getIngredient(), 1)), List.of(),
                outputs, List.of(), route("UNSPECIFIED"), new RecipeAdapter.Sequence(assembly.getLoops(), steps));
    }

    private static ProcessingRoute route(String heat) {
        return new ProcessingRoute(ResourceLocation.fromNamespaceAndPath("create", "direct"), ProcessingRoute.Heat.valueOf(heat));
    }
}
