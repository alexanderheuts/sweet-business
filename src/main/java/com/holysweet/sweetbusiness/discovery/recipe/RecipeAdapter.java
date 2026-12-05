package com.holysweet.sweetbusiness.discovery.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.List;
import java.util.Optional;

/** Reads mod-specific recipes; common discovery captures the returned stacks immediately. */
public interface RecipeAdapter {
    // Empty means unsupported recipe type; invalid supported recipes should throw and be reported.
    Optional<Contents> read(RecipeHolder<?> recipe, HolderLookup.Provider registries);

    record Contents(List<SizedIngredient> items, List<SizedFluidIngredient> fluids,
                    ItemStack itemOutput, FluidStack fluidOutput) {
        public Contents {
            items = List.copyOf(items);
            fluids = List.copyOf(fluids);
            itemOutput = itemOutput.copy();
            fluidOutput = fluidOutput.copy();
        }
    }
}
