package com.holysweet.sweetbusiness.config;

import com.holysweet.sweetbusiness.discovery.recipe.ProcessingRoute.Heat;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class CreateConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> RECIPE_TYPE_DEFAULTS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ROUTE_DEFAULTS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> RECIPE_OVERRIDES;
    public static final Map<Heat, ModConfigSpec.IntValue> HEAT_MINIMUMS;

    private CreateConfig() {}

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment("Create processing settings. Applies to Create and supported addon processing recipes.",
                "These type defaults take precedence over matching rules in sweetbusiness-tiers.toml.").push("processing");
        RECIPE_TYPE_DEFAULTS = builder.comment("Format: modid:recipe_type:tier:manual|industrial. Tiers: 1-5.",
                        "Sequenced assembly derives its tier from its steps; its recipe type does not impose a tier floor.")
                .defineList("recipeTypeDefaults", () -> List.of(
                        "create:milling:2:industrial", "create:cutting:2:industrial",
                        "create:pressing:2:industrial", "create:compacting:2:industrial",
                        "create:splashing:2:industrial", "create:filling:2:industrial",
                        "create:emptying:2:industrial", "create:mixing:2:industrial",
                        "create:basin:2:industrial", "create:sandpaper_polishing:2:manual",
                        "create:item_application:2:manual", "create:crushing:3:industrial",
                        "create:haunting:3:industrial", "create:deploying:3:industrial",
                        "create:mechanical_crafting:3:industrial"),
                        () -> "create:pressing:2:industrial", TierConfig::validateRecipeTypeRule);
        ROUTE_DEFAULTS = builder.comment("Defaults for additional processing routes, using the same format as type defaults.",
                        "create:deployer, create:fan_smoking and create:fan_blasting are route IDs, not registered recipe types.")
                .defineList("routeDefaults", () -> List.of("create:deployer:3:industrial",
                        "create:fan_smoking:2:industrial", "create:fan_blasting:2:industrial"),
                        () -> "create:deployer:3:industrial", TierConfig::validateRecipeTypeRule);
        RECIPE_OVERRIDES = builder.comment("Final overrides, bypassing type defaults and heat minimums. Tiers: 1-5.",
                        "Format: modid:recipe=tier:manual|industrial, or modid:recipe@modid:route=tier:manual|industrial.",
                        "Route-specific rules win over recipe-wide rules. Recipe-wide rules affect Create routes only.",
                        "For example: create:mixing/brass_ingot@create:direct=3:industrial",
                        "Assembly step IDs are <assembly_recipe>/step/<1-based index>; overrides also apply to these IDs.",
                        "An assembly override sets its final tier/type; each executed step still applies its own markup.")
                .defineList("recipeOverrides", List::of, () -> "create:mixing/brass_ingot=3:industrial", CreateConfig::validateRecipeOverride);
        builder.pop();
        builder.comment("Minimum tiers for declared Create heat requirements. Final recipe overrides bypass these.")
                .push("heatMinimums");
        Map<Heat, ModConfigSpec.IntValue> heat = new EnumMap<>(Heat.class);
        heat.put(Heat.NONE, builder.defineInRange("none", 2, 1, 5));
        heat.put(Heat.HEATED, builder.defineInRange("heated", 3, 1, 5));
        heat.put(Heat.SUPERHEATED, builder.defineInRange("superheated", 4, 1, 5));
        HEAT_MINIMUMS = Map.copyOf(heat);
        builder.pop();
        SPEC = builder.build();
    }

    private static boolean validateRecipeOverride(Object value) {
        if (!(value instanceof String entry)) return false;
        String[] parts = entry.split("=", -1);
        if (parts.length != 2) return false;
        String[] target = parts[0].split("@", -1);
        if (target.length > 2) return false;
        for (String id : target) {
            if (!ConfigValidators.isResourceId(id)) return false;
        }
        return ConfigValidators.isProcessingRule("sweetbusiness:override:" + parts[1], 2);
    }
}
