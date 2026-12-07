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
    Optional<List<Contents>> read(RecipeHolder<?> recipe, HolderLookup.Provider registries);

    record Contents(List<SizedIngredient> items, List<SizedFluidIngredient> fluids,
                    List<ItemResult> itemOutputs, List<FluidStack> fluidOutputs, ProcessingRoute route) {
        public Contents {
            items = List.copyOf(items);
            fluids = List.copyOf(fluids);
            itemOutputs = List.copyOf(itemOutputs);
            fluidOutputs = fluidOutputs.stream().map(FluidStack::copy).toList();
        }
    }

    static Contents direct(List<SizedIngredient> items, List<SizedFluidIngredient> fluids,
                           List<ItemResult> outputs, List<FluidStack> fluidOutputs) {
        return new Contents(items, fluids, outputs, fluidOutputs, ProcessingRoute.DIRECT);
    }

    record ItemResult(ItemStack stack, double chance) {
        public ItemResult {
            stack = stack.copy();
            if (!Double.isFinite(chance) || chance < 0 || chance > 1) {
                throw new IllegalArgumentException("Output chance must be between zero and one");
            }
        }
    }
}
