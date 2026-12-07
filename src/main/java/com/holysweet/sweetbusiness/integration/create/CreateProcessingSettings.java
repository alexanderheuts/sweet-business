package com.holysweet.sweetbusiness.integration.create;

import com.holysweet.sweetbusiness.config.CreateConfig;
import com.holysweet.sweetbusiness.discovery.recipe.ProcessingRoute.Heat;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeKey;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeTypeDiscoverer.RecipeTypeProperties;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeTypeDiscoverer.TierSource;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeTypeDiscoverer;
import com.holysweet.sweetbusiness.evaluation.recipe.ProcessingRouteEvaluator.Settings;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Captures config once on the server thread; evaluation and calculation consume only immutable settings. */
public final class CreateProcessingSettings {

    private CreateProcessingSettings() {}

    public static Settings capture() {
        Map<Heat, Integer> heat = new EnumMap<>(Heat.class);
        CreateConfig.HEAT_MINIMUMS.forEach((requirement, value) -> heat.put(requirement, value.get()));
        Map<ResourceLocation, RecipeTypeProperties> recipes = new HashMap<>();
        Map<RecipeKey, RecipeTypeProperties> routes = new HashMap<>();
        for (String entry : CreateConfig.RECIPE_OVERRIDES.get()) {
            String[] parts = entry.split("=", -1);
            String[] target = parts[0].split("@", -1);
            var rule = RecipeTypeDiscoverer.parseProperties(parts[1].split(":"), 0, TierSource.INTEGRATION,
                    "sweetbusiness-create.toml:recipeOverrides:" + entry);
            var recipe = ResourceLocation.parse(target[0]);
            if (target.length == 1) recipes.put(recipe, rule);
            else routes.put(new RecipeKey(recipe, ResourceLocation.parse(target[1])), rule);
        }
        return new Settings("create", RecipeTypeDiscoverer.parseTypeRules(CreateConfig.RECIPE_TYPE_DEFAULTS.get(),
                TierSource.INTEGRATION, "sweetbusiness-create.toml:recipeTypeDefaults:"),
                RecipeTypeDiscoverer.parseTypeRules(CreateConfig.ROUTE_DEFAULTS.get(),
                        TierSource.INTEGRATION, "sweetbusiness-create.toml:routeDefaults:"), heat, recipes, routes, "sweetbusiness-create.toml:heatMinimums.");
    }
}
