package com.holysweet.sweetbusiness.valuation.recipe;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.FluidResource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemResource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.RecipeOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.RecipeResource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeKey;
import com.holysweet.sweetbusiness.util.CalculationCancellation;
import com.holysweet.sweetbusiness.valuation.EconomyInputs;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Quantity-independent dependencies used for reachability and unresolved impact reports. */
public final class ProductionGraph {

    private ProductionGraph() {}

    public record Production(RecipeKey id, Set<RecipeResource> outputs, List<Set<RecipeResource>> ingredients) {
        public Production {
            outputs = Set.copyOf(outputs);
            ingredients = ingredients.stream().map(Set::copyOf).toList();
        }
    }

    public static List<Production> collect(EconomyInputs inputs) {
        List<Production> productions = new ArrayList<>();
        inputs.valuationRecipes().forEach(recipe -> {
            CalculationCancellation.check();
            List<Set<RecipeResource>> slots = new ArrayList<>();
            recipe.ingredients().forEach(ingredient -> {
                Set<RecipeResource> alternatives = new HashSet<>();
                ingredient.alternatives().forEach(option -> {
                    if (option.item() != Items.AIR) alternatives.add(new ItemResource(option.item()));
                });
                slots.add(alternatives);
            });
            recipe.fluidIngredients().forEach(ingredient -> {
                Set<RecipeResource> alternatives = new HashSet<>();
                ingredient.alternatives().forEach(option -> alternatives.add(new FluidResource(option.fluid())));
                slots.add(alternatives);
            });
            if (!slots.isEmpty()) productions.add(new Production(recipe.key(), recipe.outputs().stream()
                    .map(RecipeOutput::resource).collect(java.util.stream.Collectors.toSet()), slots));
        });
        inputs.crops().forEach((seed, crop) -> {
            if (!crop.hasWorldgenSource()) crop.harvestItems().forEach(output -> addGrowth(productions, "crop", seed, output));
        });
        inputs.trees().forEach((seed, tree) -> {
            if (!tree.hasWorldgenSource()) tree.outputs().keySet().forEach(output -> addGrowth(productions, "tree", seed, output));
        });
        inputs.fluids().discovery().fluids().forEach((fluid, properties) -> {
            if (properties.bucket() == null) return;
            var id = BuiltInRegistries.FLUID.getKey(fluid);
            productions.add(new Production(RecipeKey.direct(ResourceLocation.fromNamespaceAndPath("sweetbusiness",
                    "bucket_filling/" + id.getNamespace() + "/" + id.getPath())), Set.of(new ItemResource(properties.bucket())),
                    List.of(Set.of(new ItemResource(Items.BUCKET)), Set.of(new FluidResource(fluid)))));
        });
        return List.copyOf(productions);
    }

    private static void addGrowth(List<Production> productions, String kind, Item seed, Item output) {
        if (seed == output) return;
        var sourceId = BuiltInRegistries.ITEM.getKey(seed);
        var outputId = BuiltInRegistries.ITEM.getKey(output);
        var id = ResourceLocation.fromNamespaceAndPath("sweetbusiness", kind + "_growth/"
                + sourceId.getNamespace() + "/" + sourceId.getPath() + "/" + outputId.getNamespace() + "/" + outputId.getPath());
        productions.add(new Production(RecipeKey.direct(id), Set.of(new ItemResource(output)), List.of(Set.of(new ItemResource(seed)))));
    }
}
