package com.holysweet.sweetbusiness.integration.create;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeAdapter;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.util.Optional;

public final class CreateRecipeAdapter implements RecipeAdapter {

    @Override
    public Optional<Contents> read(RecipeHolder<?> holder, HolderLookup.Provider registries) {
        if (holder.value() instanceof SequencedAssemblyRecipe) {
            // Prevent the generic single-result lookup from misreading weighted assembly outcomes.
            throw new IllegalArgumentException("Create sequenced assembly is not supported yet");
        }
        if (!(holder.value() instanceof ProcessingRecipe<?, ?> recipe)) return Optional.empty();
        var items = recipe.getIngredients().stream().filter(ingredient -> !ingredient.isEmpty())
                .map(ingredient -> new SizedIngredient(ingredient, 1)).toList();
        var outputs = recipe.getRollableResults().stream()
                .map(output -> new ItemResult(output.getStack(), Math.min(1, output.getChance()))).toList();
        return Optional.of(new Contents(items, recipe.getFluidIngredients(), outputs, recipe.getFluidResults()));
    }
}
