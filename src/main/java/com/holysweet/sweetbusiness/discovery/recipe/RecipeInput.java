package com.holysweet.sweetbusiness.discovery.recipe;

import com.holysweet.sweetbusiness.discovery.fluid.FluidDiscoverer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public record RecipeInput(ResourceLocation id, RecipeType<?> type, RecipeOutput output,
                          List<IngredientInput> ingredients, List<FluidIngredientInput> fluidIngredients) {

    public RecipeInput {
        ingredients = List.copyOf(ingredients);
        fluidIngredients = List.copyOf(fluidIngredients);
    }
    public sealed interface RecipeOutput permits ItemOutput, FluidOutput {
        int amount();

        // Economic values are per item or per bucket; recipe fluid quantities remain in mB.
        double units();

        RecipeResource resource();
    }

    public sealed interface RecipeResource permits ItemResource, FluidResource {}

    public record ItemResource(Item item) implements RecipeResource {}

    public record FluidResource(Fluid fluid) implements RecipeResource {
        public FluidResource {
            fluid = FluidDiscoverer.sourceFluid(fluid);
        }
    }

    public record ItemOutput(Item item, int amount) implements RecipeOutput {
        public ItemOutput {
            if (item == Items.AIR) throw new IllegalArgumentException("Item output cannot be air");
            if (amount <= 0) throw new IllegalArgumentException("Item output amount must be positive");
        }

        @Override
        public double units() {
            return amount;
        }

        @Override
        public RecipeResource resource() {
            return new ItemResource(item);
        }
    }

    public record FluidOutput(Fluid fluid, int amount) implements RecipeOutput {
        public FluidOutput {
            fluid = FluidDiscoverer.sourceFluid(fluid);
            if (fluid == Fluids.EMPTY) throw new IllegalArgumentException("Fluid output cannot be empty");
            if (amount <= 0) throw new IllegalArgumentException("Fluid output amount must be positive");
        }

        @Override
        public double units() {
            return (double) amount / FluidType.BUCKET_VOLUME;
        }

        @Override
        public RecipeResource resource() {
            return new FluidResource(fluid);
        }
    }

    public record IngredientInput(List<IngredientOption> alternatives, int amount) {
        public IngredientInput {
            alternatives = List.copyOf(alternatives);
            if (amount <= 0) throw new IllegalArgumentException("Ingredient amount must be positive");
        }
    }

    public record IngredientOption(Item item, @Nullable Item remainder) {}

    public record FluidIngredientInput(List<FluidOption> alternatives) {
        public FluidIngredientInput {
            alternatives = List.copyOf(alternatives);
        }
    }

    public record FluidOption(Fluid fluid, int amount) {
        public FluidOption {
            fluid = FluidDiscoverer.sourceFluid(fluid);
            if (fluid == Fluids.EMPTY) throw new IllegalArgumentException("Fluid ingredient cannot be empty");
            if (amount <= 0) throw new IllegalArgumentException("Fluid ingredient amount must be positive");
        }
    }

}
