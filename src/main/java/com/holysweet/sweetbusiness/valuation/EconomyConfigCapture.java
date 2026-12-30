package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.config.TierConfig;
import com.holysweet.sweetbusiness.config.ValuationConfig;
import com.holysweet.sweetbusiness.discovery.fluid.FluidDiscoverer;
import com.holysweet.sweetbusiness.evaluation.recipe.ProcessingRouteEvaluator;
import com.holysweet.sweetbusiness.evaluation.recipe.RecipeTypeEvaluator;
import com.holysweet.sweetbusiness.evaluation.recipe.RecipeTypeEvaluator.RecipeTypeProperties;
import com.holysweet.sweetbusiness.evaluation.recipe.RecipeTypeEvaluator.TierSource;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.util.TagResolver;
import com.holysweet.sweetbusiness.valuation.EconomyInputs.ConfiguredAnchor;
import com.holysweet.sweetbusiness.valuation.EconomyInputs.ProcessingSettings;
import com.holysweet.sweetbusiness.valuation.EconomyInputs.RewardCurrency;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AnchorSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class EconomyConfigCapture {

    private static final Logger LOGGER = LoggerFactory.getLogger(EconomyConfigCapture.class);

    private EconomyConfigCapture() {}

    static Set<ResourceLocation> captureRecipeBlacklist() {
        return ValuationConfig.RECIPE_BLACKLIST.get().stream()
                .map(ResourceLocation::parse)
                .collect(Collectors.toUnmodifiableSet());
    }

    static RecipeTypeEvaluator.Settings captureTierSettings() {
        RecipeTypeProperties globalDefault = new RecipeTypeProperties(
                TierConfig.GLOBAL_DEFAULT_TIER.get(), TierSource.GLOBAL_DEFAULT,
                "global_default", "manual".equals(TierConfig.GLOBAL_DEFAULT_TYPE.get()));
        Map<String, RecipeTypeProperties> namespaceDefaults =
                RecipeTypeEvaluator.parseNamespaceRules(TierConfig.NAMESPACE_DEFAULTS.get());
        Map<ResourceLocation, RecipeTypeProperties> overrides =
                RecipeTypeEvaluator.parseTypeRules(TierConfig.RECIPE_TYPE_OVERRIDES.get(), TierSource.OVERRIDE, "");
        return new RecipeTypeEvaluator.Settings(globalDefault, namespaceDefaults, overrides);
    }

    static ProcessingSettings captureProcessingSettings(Map<RecipeType<?>, RecipeTypeProperties> rules,
                                                        ProcessingRouteEvaluator.Settings routeSettings,
                                                        RecipeTypeProperties globalDefault) {
        Map<RecipeType<?>, RecipeTypeProperties> merged = new HashMap<>(rules);
        merged.replaceAll((type, properties) -> routeSettings.typeDefaults().getOrDefault(
                BuiltInRegistries.RECIPE_TYPE.getKey(type), properties));
        Map<Integer, Double> tierBonuses = new HashMap<>();
        ValuationConfig.TIER_PROCESSING_BONUSES.forEach((tier, bonus) -> tierBonuses.put(tier, bonus.get()));
        return new ProcessingSettings(merged, globalDefault,
                ValuationConfig.BASE_PROCESSING_BONUS.get(), ValuationConfig.MANUAL_PROCESSING_BONUS.get(),
                tierBonuses, Map.of(), Map.of());
    }

    static Map<Item, ConfiguredAnchor> captureConfiguredAnchors() {
        Map<Item, ConfiguredAnchor> anchors = new HashMap<>();
        collectConfiguredAnchors(ValuationConfig.BASE_TAGS.get(), true, anchors);
        collectConfiguredAnchors(ValuationConfig.BASE_ITEMS.get(), false, anchors);
        return anchors;
    }

    static RewardCurrency captureRewardCurrency() {
        String configuredId = ValuationConfig.REWARD_ITEM.get();
        ResourceLocation id = ResourceLocation.tryParse(configuredId);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        if (item == Items.AIR) {
            LOGGER.error("Invalid or missing reward item '{}'. Falling back to minecraft:emerald with the configured reward item value.", configuredId);
            item = Items.EMERALD;
        }
        return new RewardCurrency(item, ValuationConfig.REWARD_ITEM_VALUE.get());
    }

    static Map<Fluid, ConfiguredAnchor> captureFluidOverrides() {
        Map<Fluid, ConfiguredAnchor> overrides = new HashMap<>();
        for (String entry : ValuationConfig.BASE_FLUIDS.get()) {
            String[] parts = entry.split("=", -1);
            ResourceLocation id = ResourceLocation.parse(parts[0]);
            if (!BuiltInRegistries.FLUID.containsKey(id) || BuiltInRegistries.FLUID.get(id) == Fluids.EMPTY) continue;
            Fluid fluid = FluidDiscoverer.sourceFluid(BuiltInRegistries.FLUID.get(id));
            String[] settings = parts[1].split(";", -1);
            int tier = settings.length == 2 ? Integer.parseInt(settings[1]) : Constants.BASE_TECH_LEVEL;
            overrides.put(fluid, new ConfiguredAnchor(ItemValuation.createOverride(Double.parseDouble(settings[0]), tier),
                    new AnchorSource("config", id.toString())));
        }
        return Map.copyOf(overrides);
    }

    static List<ServerLevel> selectWorldgenLevels(MinecraftServer server) {
        Set<ResourceLocation> excludedDimensions = new HashSet<>();
        ValuationConfig.EXCLUDED_DIMENSIONS.get().forEach(id -> excludedDimensions.add(ResourceLocation.parse(id)));
        List<ServerLevel> levels = new ArrayList<>();
        for (var level : server.getAllLevels()) {
            if (!excludedDimensions.contains(level.dimension().location())) levels.add(level);
        }
        return List.copyOf(levels);
    }

    private static void collectConfiguredAnchors(List<? extends String> entries, boolean isTag,
                                                 Map<Item, ConfiguredAnchor> anchors) {
        for (String entry : entries) {
            String[] parts = entry.split("=", -1);
            if (parts.length != 2) continue;

            String identifier = parts[0];
            String[] valParts = parts[1].split(";", -1);

            double baseValue;
            int techLevel = Constants.BASE_TECH_LEVEL;
            try {
                baseValue = Double.parseDouble(valParts[0]);
                if (valParts.length > 1) {
                    techLevel = Integer.parseInt(valParts[1]);
                }
            } catch (NumberFormatException exception) {
                continue;
            }
            if (!ValueMath.isUsable(baseValue)
                    || techLevel < Constants.MIN_CONTRACT_TIER || techLevel > Constants.MAX_CONTRACT_TIER) {
                LOGGER.warn("Ignoring invalid configured {} anchor '{}'.", isTag ? "tag" : "item", entry);
                continue;
            }

            Set<Item> resolvedItems = isTag ? TagResolver.resolveTag(identifier) : TagResolver.resolveItem(identifier);
            for (Item item : resolvedItems) {
                anchors.put(item, new ConfiguredAnchor(ItemValuation.createOverride(baseValue, techLevel),
                        new AnchorSource("config", (isTag ? "#" : "") + identifier)));
            }
        }
    }
}
