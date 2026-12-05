package com.holysweet.sweetbusiness.valuation;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import com.holysweet.sweetbusiness.valuation.fluid.FluidValuator.FluidValue;
import javax.annotation.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.List;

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

    public record SourceStep(String source, String detail, int outputCount,
                             double markupPercentage, List<IngredientUse> ingredients, List<FluidUse> fluids) {
        public SourceStep {
            ingredients = List.copyOf(ingredients);
            fluids = List.copyOf(fluids);
        }

        public SourceStep(String source, String detail, int outputCount,
                          double markupPercentage, List<IngredientUse> ingredients) {
            this(source, detail, outputCount, markupPercentage, ingredients, List.of());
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
