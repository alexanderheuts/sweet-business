package com.holysweet.sweetbusiness.evaluation.recipe;

import com.holysweet.sweetbusiness.discovery.recipe.ProcessingRoute;
import com.holysweet.sweetbusiness.discovery.recipe.ProcessingRoute.Heat;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeKey;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeTypeDiscoverer.RecipeTypeProperties;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeTypeDiscoverer.TierSource;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

public final class ProcessingRouteEvaluator {

    private ProcessingRouteEvaluator() {}

    public record Settings(String routeNamespace, Map<ResourceLocation, RecipeTypeProperties> typeDefaults,
                           Map<ResourceLocation, RecipeTypeProperties> routeDefaults,
                           Map<Heat, Integer> heatMinimums,
                           Map<ResourceLocation, RecipeTypeProperties> recipeOverrides,
                           Map<RecipeKey, RecipeTypeProperties> routeOverrides, String heatRulePrefix) {
        public static final Settings EMPTY = new Settings("", Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), "");

        public Settings {
            typeDefaults = Map.copyOf(typeDefaults);
            routeDefaults = Map.copyOf(routeDefaults);
            heatMinimums = Map.copyOf(heatMinimums);
            recipeOverrides = Map.copyOf(recipeOverrides);
            routeOverrides = Map.copyOf(routeOverrides);
        }
    }

    public static RecipeTypeProperties evaluate(RecipeInput recipe, RecipeTypeProperties base, Settings settings) {
        return evaluate(recipe.key(), recipe.route(), base, settings);
    }

    public static RecipeTypeProperties evaluate(RecipeKey key, ProcessingRoute route, RecipeTypeProperties base, Settings settings) {
        if (!route.id().getNamespace().equals(settings.routeNamespace())) return base;
        var override = settings.routeOverrides().get(key);
        if (override == null) override = settings.recipeOverrides().get(key.recipe());
        if (override != null) return override;

        var properties = settings.routeDefaults().getOrDefault(route.id(), base);
        int minimum = settings.heatMinimums().getOrDefault(route.heat(), 1);
        if (minimum <= properties.techTier()) return properties;
        return new RecipeTypeProperties(minimum, TierSource.INTEGRATION,
                properties.matchedRule() + "; " + settings.heatRulePrefix()
                        + route.heat().name().toLowerCase(java.util.Locale.ROOT), properties.isManual());
    }

    public static RecipeTypeProperties assembly(RecipeInput recipe, List<RecipeTypeProperties> steps, Settings settings) {
        var override = settings.routeOverrides().get(recipe.key());
        if (override == null) override = settings.recipeOverrides().get(recipe.id());
        if (override != null) return override;
        int tier = steps.stream().mapToInt(RecipeTypeProperties::techTier).max().orElseThrow();
        boolean manual = steps.stream().anyMatch(RecipeTypeProperties::isManual);
        return new RecipeTypeProperties(tier, TierSource.INTEGRATION, "Highest assembly step tier", manual);
    }
}
