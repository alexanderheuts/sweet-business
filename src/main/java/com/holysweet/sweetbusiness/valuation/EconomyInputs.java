package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeKey;
import com.holysweet.sweetbusiness.evaluation.recipe.RecipeTypeEvaluator.RecipeTypeProperties;
import com.holysweet.sweetbusiness.evaluation.entity.EntityTierEvaluator.EntityTier;
import com.holysweet.sweetbusiness.evaluation.renewable.CropEvaluator.CropEvaluation;
import com.holysweet.sweetbusiness.evaluation.renewable.TreeEvaluator.TreeEvaluation;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AnchorSource;
import com.holysweet.sweetbusiness.valuation.entity.EntityDropEvaluator.DropAnchor;
import com.holysweet.sweetbusiness.valuation.fluid.FluidInputs;
import com.holysweet.sweetbusiness.valuation.recipe.ProcessingTax;
import com.holysweet.sweetbusiness.valuation.renewable.TreeValuator.TreeValue;
import com.holysweet.sweetbusiness.valuation.renewable.TreeValuator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record EconomyInputs(Map<Item, ConfiguredAnchor> configuredAnchors, List<BlockAnchors> blocks,
                            Map<Item, CropEvaluation> crops, Map<Item, ItemValuation> naturalCropAnchors,
                            Map<Item, TreeEvaluation> trees, Map<Item, TreeValue> naturalTreeAnchors,
                            TreeValuator.Settings treeSettings,
                            Map<Item, DropAnchor> mobAnchors, Map<Item, List<DropAnchor>> mobAnchorSources,
                            Map<EntityType<?>, EntityTier> entityTiers,
                            Map<EntityType<?>, String> unidentifiedEntities,
                            Map<EntityType<?>, Map<Item, Double>> entityDrops,
                            List<RecipeInput> recipes, ProcessingSettings processing, FluidInputs fluids,
                            Map<ResourceLocation, String> recipeDiscoveryFailures, Set<Item> excludedItems,
                            Set<ResourceLocation> recipeBlacklist, RewardCurrency rewardCurrency) {

    public EconomyInputs {
        configuredAnchors = Map.copyOf(configuredAnchors);
        blocks = List.copyOf(blocks);
        crops = Map.copyOf(crops);
        naturalCropAnchors = Map.copyOf(naturalCropAnchors);
        trees = Map.copyOf(trees);
        naturalTreeAnchors = Map.copyOf(naturalTreeAnchors);
        mobAnchors = Map.copyOf(mobAnchors);
        Map<Item, List<DropAnchor>> sources = new HashMap<>();
        mobAnchorSources.forEach((item, candidates) -> sources.put(item, List.copyOf(candidates)));
        mobAnchorSources = Map.copyOf(sources);
        entityTiers = Map.copyOf(entityTiers);
        unidentifiedEntities = Map.copyOf(unidentifiedEntities);
        Map<EntityType<?>, Map<Item, Double>> drops = new HashMap<>();
        entityDrops.forEach((type, values) -> drops.put(type, Map.copyOf(values)));
        entityDrops = Map.copyOf(drops);
        excludedItems = Set.copyOf(excludedItems);
        recipeBlacklist = Set.copyOf(recipeBlacklist);
        recipes = List.copyOf(recipes);
        recipeDiscoveryFailures = Map.copyOf(recipeDiscoveryFailures);
    }

    public List<RecipeInput> valuationRecipes() {
        return recipes.stream().filter(recipe -> !recipeBlacklist.contains(recipe.id())).toList();
    }

    public record RewardCurrency(Item item, double value) {}

    public record ConfiguredAnchor(ItemValuation value, AnchorSource source) {}

    public record BlockAnchors(Item item, double value, int techLevel, AnchorSource source,
                               Map<Item, Double> drops, ResourceLocation lootTableId) {
        public BlockAnchors {
            drops = Map.copyOf(drops);
        }
    }

    public record ProcessingSettings(Map<RecipeType<?>, RecipeTypeProperties> rules,
                                     RecipeTypeProperties defaults, double baseBonus, double manualBonus,
                                     Map<Integer, Double> tierBonuses, Map<RecipeKey, RecipeTypeProperties> routes,
                                     Map<RecipeInput.AssemblyStep, RecipeTypeProperties> assemblySteps) {
        public ProcessingSettings {
            rules = Map.copyOf(rules);
            routes = Map.copyOf(routes);
            assemblySteps = Map.copyOf(assemblySteps);
            tierBonuses = Map.copyOf(tierBonuses);
        }

        public RecipeTypeProperties properties(RecipeType<?> type) {
            return rules.getOrDefault(type, defaults);
        }

        public RecipeTypeProperties properties(RecipeInput recipe) {
            return routes.getOrDefault(recipe.key(), properties(recipe.type()));
        }

        public RecipeTypeProperties properties(RecipeInput.AssemblyStep step) {
            return assemblySteps.getOrDefault(step, properties(step.type()));
        }

        public ProcessingTax tax(RecipeInput.AssemblyStep step) {
            return tax(properties(step));
        }

        public ProcessingSettings withRoutes(Map<RecipeKey, RecipeTypeProperties> resolved,
                                             Map<RecipeInput.AssemblyStep, RecipeTypeProperties> steps) {
            return new ProcessingSettings(rules, defaults, baseBonus, manualBonus, tierBonuses, resolved, steps);
        }

        public ProcessingTax tax(RecipeInput recipe) {
            return tax(properties(recipe));
        }

        private ProcessingTax tax(RecipeTypeProperties properties) {
            return new ProcessingTax(baseBonus, tierBonuses.getOrDefault(properties.techTier(), 0.0),
                    properties.isManual() ? manualBonus : 0.0);
        }
    }
}
