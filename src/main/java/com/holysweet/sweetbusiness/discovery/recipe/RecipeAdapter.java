package com.holysweet.sweetbusiness.discovery.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Reads mod-specific recipes; common discovery captures the returned stacks immediately. */
public interface RecipeAdapter {
    // Empty means unsupported recipe type; invalid supported recipes should throw and be reported.
    Optional<List<Contents>> read(RecipeHolder<?> recipe, HolderLookup.Provider registries);

    default Set<Item> excludedItems(RecipeHolder<?> recipe) {
        return Set.of();
    }

    record Sequence(int loops, List<Step> steps) {
        public Sequence {
            steps = List.copyOf(steps);
        }
    }

    record Step(ResourceLocation id, RecipeType<?> type, ProcessingRoute route,
                List<SizedIngredient> items, List<SizedFluidIngredient> fluids, Set<Item> reusableItems) {
        public Step {
            reusableItems = Set.copyOf(reusableItems);
            items = List.copyOf(items);
            fluids = List.copyOf(fluids);
        }
    }

    record Contents(List<SizedIngredient> items, List<SizedFluidIngredient> fluids,
                    List<ItemResult> itemOutputs, List<FluidStack> fluidOutputs, ProcessingRoute route,
                    @Nullable Sequence sequence, Set<Item> reusableItems) {
        public Contents(List<SizedIngredient> items, List<SizedFluidIngredient> fluids,
                        List<ItemResult> itemOutputs, List<FluidStack> fluidOutputs, ProcessingRoute route) {
            this(items, fluids, itemOutputs, fluidOutputs, route, null, Set.of());
        }

        public Contents(List<SizedIngredient> items, List<SizedFluidIngredient> fluids,
                        List<ItemResult> itemOutputs, List<FluidStack> fluidOutputs, ProcessingRoute route,
                        @Nullable Sequence sequence) {
            this(items, fluids, itemOutputs, fluidOutputs, route, sequence, Set.of());
        }

        public Contents(List<SizedIngredient> items, List<SizedFluidIngredient> fluids,
                        List<ItemResult> itemOutputs, List<FluidStack> fluidOutputs, ProcessingRoute route,
                        Set<Item> reusableItems) {
            this(items, fluids, itemOutputs, fluidOutputs, route, null, reusableItems);
        }

        public Contents {
            items = List.copyOf(items);
            fluids = List.copyOf(fluids);
            itemOutputs = List.copyOf(itemOutputs);
            fluidOutputs = fluidOutputs.stream().map(FluidStack::copy).toList();
            reusableItems = Set.copyOf(reusableItems);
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
