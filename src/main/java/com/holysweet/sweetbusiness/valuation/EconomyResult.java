package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.discovery.recipe.ProcessingRoute;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeTypeDiscoverer.RecipeTypeProperties;
import com.holysweet.sweetbusiness.valuation.fluid.FluidValuator.FluidValue;
import javax.annotation.Nullable;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record EconomyResult(Map<Item, ItemValuation> itemValues, Map<Item, AnchorSource> anchorSources,
                            Map<Item, SourceStep> sourceSteps, Map<Fluid, FluidValue> fluidValues,
                            int iterations, int unresolvedRecipes) {

    public EconomyResult {
        itemValues = Map.copyOf(itemValues);
        anchorSources = Map.copyOf(anchorSources);
        sourceSteps = Map.copyOf(sourceSteps);
        fluidValues = Map.copyOf(fluidValues);
    }

    public record AnchorSource(String type, String detail) {}
    public record AnchorEntry(ItemValuation valuation, String source, String sourceDetail) {}

    // A selected dependency may later get cheaper; retain the path actually used for this cost.
    public record ProductionPath(ItemValuation valuation, SourceStep step) {}

    public record IngredientUse(Item item, @Nullable Item remainder, double cost, @Nullable ProductionPath path, int amount) {
        public IngredientUse(Item item, @Nullable Item remainder, double cost) {
            this(item, remainder, cost, null, 1);
        }

        public IngredientUse(Item item, @Nullable Item remainder, double cost, @Nullable ProductionPath path) {
            this(item, remainder, cost, path, 1);
        }
    }

    public record FluidUse(Fluid fluid, int amount, double cost, @Nullable ProductionPath path) {}

    public record RecipeProcessing(ProcessingRoute route, RecipeTypeProperties properties) {}

    public record AssemblyOperation(int loop, int step, String recipeType, RecipeProcessing processing,
                                    double markupPercentage, double costBeforeMarkup, double costAfterMarkup,
                                    List<IngredientUse> ingredients, List<FluidUse> fluids) {
        public AssemblyOperation {
            ingredients = List.copyOf(ingredients);
            fluids = List.copyOf(fluids);
        }
    }

    public record AssemblyTrace(int loops, int stepsPerLoop, List<AssemblyOperation> operations) {
        public AssemblyTrace {
            operations = List.copyOf(operations);
        }
    }

    public record SourceStep(String source, String detail, double outputCount,
                             double markupPercentage, List<IngredientUse> ingredients, List<FluidUse> fluids,
                             int outputShares, @Nullable RecipeProcessing processing, @Nullable AssemblyTrace assembly) {
        public SourceStep {
            ingredients = List.copyOf(ingredients);
            fluids = List.copyOf(fluids);
        }

        public SourceStep(String source, String detail, double outputCount, double markupPercentage,
                          List<IngredientUse> ingredients, List<FluidUse> fluids,
                          int outputShares, @Nullable RecipeProcessing processing) {
            this(source, detail, outputCount, markupPercentage, ingredients, fluids, outputShares, processing, null);
        }

        public SourceStep(String source, String detail, double outputCount,
                          double markupPercentage, List<IngredientUse> ingredients, List<FluidUse> fluids) {
            this(source, detail, outputCount, markupPercentage, ingredients, fluids, 1, null);
        }

        public SourceStep(String source, String detail, double outputCount,
                          double markupPercentage, List<IngredientUse> ingredients) {
            this(source, detail, outputCount, markupPercentage, ingredients, List.of(), 1, null);
        }
    }

    public ItemValuation getValuation(Item item) {
        return itemValues.getOrDefault(item, ItemValuation.UNKNOWN);
    }

    public Map<Item, AnchorEntry> getAnchors() {
        Map<Item, AnchorEntry> anchors = new HashMap<>();
        anchorSources.forEach((item, source) -> anchors.put(item,
                new AnchorEntry(itemValues.get(item), source.type(), source.detail())));
        return Map.copyOf(anchors);
    }
}
