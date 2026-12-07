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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record RecipeInput(ResourceLocation id, RecipeType<?> type, List<RecipeOutput> outputs,
                          List<IngredientInput> ingredients, List<FluidIngredientInput> fluidIngredients, ProcessingRoute route,
                          @Nullable Assembly assembly) {

    public RecipeInput {
        Map<RecipeResource, Double> yields = new LinkedHashMap<>();
        outputs.stream().filter(output -> output.amount() > 0)
                .forEach(output -> yields.merge(output.resource(), output.amount(), Double::sum));
        outputs = yields.entrySet().stream().<RecipeOutput>map(entry -> switch (entry.getKey()) {
            case ItemResource item -> new ItemOutput(item.item(), entry.getValue());
            case FluidResource fluid -> new FluidOutput(fluid.fluid(), entry.getValue());
        }).toList();
        if (outputs.isEmpty()) throw new IllegalArgumentException("Recipe must have a positive-yield output");
        ingredients = List.copyOf(ingredients);
        fluidIngredients = List.copyOf(fluidIngredients);
    }

    public record Assembly(int loops, List<IngredientInput> starter, List<AssemblyStep> steps) {
        public Assembly {
            if (loops <= 0 || steps.isEmpty()) throw new IllegalArgumentException("Assembly needs loops and steps");
            if (loops > Integer.MAX_VALUE / steps.size()) throw new ArithmeticException("integer overflow");
            starter = List.copyOf(starter);
            steps = List.copyOf(steps);
        }

        public int operations() {
            return loops * steps.size();
        }
    }

    public record AssemblyStep(ResourceLocation id, RecipeType<?> type, ProcessingRoute route,
                               List<IngredientInput> ingredients, List<FluidIngredientInput> fluids) {
        public AssemblyStep {
            ingredients = List.copyOf(ingredients);
            fluids = List.copyOf(fluids);
        }

        public RecipeKey key() {
            return new RecipeKey(id, route.id());
        }
    }

    public RecipeKey key() {
        return new RecipeKey(id, route.id());
    }

    public sealed interface RecipeOutput permits ItemOutput, FluidOutput {
        double amount();

        // Output amounts are expected yields, in items or mB; fluid prices remain per bucket.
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

    public record ItemOutput(Item item, double amount) implements RecipeOutput {
        public ItemOutput {
            if (item == Items.AIR) throw new IllegalArgumentException("Item output cannot be air");
            if (!Double.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid expected item yield");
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

    public record FluidOutput(Fluid fluid, double amount) implements RecipeOutput {
        public FluidOutput {
            fluid = FluidDiscoverer.sourceFluid(fluid);
            if (fluid == Fluids.EMPTY) throw new IllegalArgumentException("Fluid output cannot be empty");
            if (!Double.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid expected fluid yield");
        }

        @Override
        public double units() {
            return amount / FluidType.BUCKET_VOLUME;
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
