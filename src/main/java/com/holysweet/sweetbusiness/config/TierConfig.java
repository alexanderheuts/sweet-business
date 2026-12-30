package com.holysweet.sweetbusiness.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public final class TierConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue GLOBAL_DEFAULT_TIER;
    public static final ModConfigSpec.ConfigValue<String> GLOBAL_DEFAULT_TYPE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> NAMESPACE_DEFAULTS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> RECIPE_TYPE_OVERRIDES;
    public static final ModConfigSpec.IntValue BUCKET_FILLING_TIER;
    public static final ModConfigSpec.ConfigValue<String> BUCKET_FILLING_TYPE;

    private TierConfig() {}

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment(
                "Processing Tier and Supply Chain Settings",
                "These settings determine the baseline technological tier of recipes and whether they require manual labor."
        ).push("processing_tiers");

        GLOBAL_DEFAULT_TIER = builder
                .comment("The default tech tier for any recipe type not explicitly defined below.")
                .defineInRange("globalDefaultTier", 1, 1, 5);

        GLOBAL_DEFAULT_TYPE = builder
                .comment("The default processing type: 'manual' or 'industrial'.",
                        "Recipe type overrides take precedence over namespace defaults, then global defaults.")
                .define("globalDefaultType", "industrial", ConfigValidators::isProcessingType);

        NAMESPACE_DEFAULTS = builder
                .comment("Baseline tech tiers and processing types for entire mods.",
                        "Format: 'modid:tier:manual' or 'modid:tier:industrial' (tier: 1-5)")
                .defineList("namespaceDefaults",
                        () -> List.of(
                                "minecraft:1:industrial"
                        ),
                        () -> "minecraft:1:industrial",
                        TierConfig::validateNamespaceRule);

        RECIPE_TYPE_OVERRIDES = builder
                .comment("Specific tech tier and processing type overrides within a mod.",
                        "Format: 'modid:recipe_type:tier:manual' or 'modid:recipe_type:tier:industrial' (tier: 1-5)")
                .defineList("recipeTypeOverrides",
                        () -> List.of(
                                "minecraft:smithing:1:manual",
                                "minecraft:campfire_cooking:1:manual",
                                "minecraft:stonecutting:1:manual",
                                "minecraft:crafting:1:manual"
                        ),
                        () -> "minecraft:crafting:1:manual",
                        TierConfig::validateRecipeTypeRule);

        builder.push("bucketFilling");
        BUCKET_FILLING_TIER = builder.comment("Tier of filling a standard bucket; this is not a registered recipe type.")
                .defineInRange("tier", 1, 1, 5);
        BUCKET_FILLING_TYPE = builder.comment("Processing type: 'manual' or 'industrial'.")
                .define("type", "manual", ConfigValidators::isProcessingType);
        builder.pop();
        builder.pop();
        SPEC = builder.build();
    }

    private static boolean validateNamespaceRule(Object obj) {
        return ConfigValidators.isProcessingRule(obj, 1);
    }

    public static boolean validateRecipeTypeRule(Object obj) {
        return ConfigValidators.isProcessingRule(obj, 2);
    }
}
