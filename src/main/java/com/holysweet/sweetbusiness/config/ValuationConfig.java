package com.holysweet.sweetbusiness.config;

import com.holysweet.sweetbusiness.util.Constants;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ValuationConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.ConfigValue<String> REWARD_ITEM;
    public static final ModConfigSpec.DoubleValue REWARD_ITEM_VALUE;
    public static final ModConfigSpec.DoubleValue TERRAIN_BASELINE;
    public static final ModConfigSpec.DoubleValue CROP_BASELINE;
    public static final ModConfigSpec.DoubleValue SAPLING_BASELINE;
    public static final ModConfigSpec.DoubleValue TREE_WOOD_BASELINE;
    public static final ModConfigSpec.DoubleValue RENEWABLE_FLUID_BASELINE;
    public static final ModConfigSpec.DoubleValue NON_RENEWABLE_FLUID_BASELINE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BASE_FLUIDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BASE_ITEMS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BASE_TAGS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> EXCLUDED_DIMENSIONS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> RECIPE_BLACKLIST;
    public static final ModConfigSpec.DoubleValue BASE_PROCESSING_BONUS;
    public static final ModConfigSpec.DoubleValue MANUAL_PROCESSING_BONUS;
    public static final Map<Integer, ModConfigSpec.DoubleValue> TIER_PROCESSING_BONUSES;
    public static final ModConfigSpec.DoubleValue MOB_XP_VALUE_MULTIPLIER;

    private ValuationConfig() {}

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment(
                "Economy and Valuation Engine Settings",
                "WARNING: Changing these configurations can seriously destabilize fair economy balancing.",
                "Increasing the value of boring blocks, or specific items like diamonds, cascades all the way through the recipe tree.",
                "Only alter these values if you fully understand the mathematical impact."
        ).push("valuation");

        REWARD_ITEM = builder
                .comment("Item ID used as the reward currency. Its configured value overrides all other valuation sources, and the item is automatically excluded from contract requests.",
                        "Invalid, missing, or air items log an error and fall back to minecraft:emerald.")
                .define("rewardItem", "minecraft:emerald");
        REWARD_ITEM_VALUE = builder
                .comment("Fixed economic value per reward item. Must be positive and finite. Defaults to 1.")
                .defineInRange("rewardItemValue", 1.0, Double.MIN_VALUE, Double.MAX_VALUE);

        TERRAIN_BASELINE = builder
                .comment("The baseline point value assigned to common 'boring' terrain blocks.",
                        "Keep this low so dirt/stone doesn't rival the value of ores.")
                .defineInRange("terrainBaseline", 0.002, 0.000001, 1.0);

        CROP_BASELINE = builder
                .comment("Wheat-seed reference value for naturally sourced crop planting items and harvests.",
                        "Applies per item, independent of harvest yield. Explicit item and tag overrides take precedence.")
                .defineInRange("cropBaseline", Constants.DEFAULT_CROP_BASELINE, 0.000001, Double.MAX_VALUE);

        SAPLING_BASELINE = builder
                .comment("Per-item baseline for naturally sourced saplings and tree fruit.")
                .defineInRange("saplingBaseline", Constants.DEFAULT_SAPLING_BASELINE, 0.000001, Double.MAX_VALUE);
        TREE_WOOD_BASELINE = builder
                .comment("Per-item baseline for naturally sourced tree logs, sheared leaves, and roots.",
                        "Recipe-derived trees scale woody outputs by treeWoodBaseline / saplingBaseline.")
                .defineInRange("treeWoodBaseline", Constants.DEFAULT_TREE_WOOD_BASELINE, 0.000001, Double.MAX_VALUE);

        BASE_ITEMS = builder
                .comment("Define base individual items, starting values, and optional tech levels.",
                        "Format: 'namespace:item_id=value;techLevel' (Tech level is optional, defaults to 1)")
                .defineList("baseItems",
                        () -> List.of(
                                // Sources not yet covered by discovery
                                "minecraft:obsidian=0.5",
                                "minecraft:amethyst_shard=1.0;2",
                                "minecraft:kelp=0.1",
                                "minecraft:sugar_cane=0.1",
                                "minecraft:bamboo=0.01",
                                "minecraft:cocoa_beans=0.1",
                                "minecraft:sweet_berries=0.1",
                                "minecraft:pumpkin_seeds=0.1",
                                "minecraft:melon_seeds=0.1",
                                "minecraft:red_mushroom=0.1",
                                "minecraft:brown_mushroom=0.1",
                                "minecraft:nether_wart=0.1",
                                "minecraft:cactus=0.1",
                                "minecraft:chorus_fruit=0.5;3",
                                "minecraft:egg=0.5",
                                "minecraft:honeycomb=0.5",
                                "minecraft:nether_star=50.0;5",

                                // Stripping and Nether fungus growth are not discovered yet
                                "minecraft:stripped_acacia_log=0.1",
                                "minecraft:stripped_birch_log=0.1",
                                "minecraft:stripped_cherry_log=0.1",
                                "minecraft:stripped_dark_oak_log=0.1",
                                "minecraft:stripped_jungle_log=0.1",
                                "minecraft:stripped_mangrove_log=0.1",
                                "minecraft:stripped_oak_log=0.1",
                                "minecraft:stripped_spruce_log=0.1",
                                "minecraft:crimson_stem=0.1",
                                "minecraft:stripped_crimson_stem=0.1",
                                "minecraft:warped_stem=0.1",
                                "minecraft:stripped_warped_stem=0.1"
                        ),
                        () -> "",
                        ValuationConfig::validateAnchorEntry);

        BASE_TAGS = builder
                .comment("Define base tags, starting values, and optional tech levels.",
                        "Format: 'namespace:tag_id=value;techLevel' (Do NOT use the # prefix)")
                .defineListAllowEmpty("baseTags", List.of(),
                        () -> "minecraft:logs=0.1",
                        ValuationConfig::validateAnchorEntry);

        RECIPE_BLACKLIST = builder
                .comment("Recipe IDs excluded from valuation across all processing routes. Intended for bootstrap or starter recipes that should unlock progression without determining economic values.")
                .defineListAllowEmpty("recipeBlacklist", List.of(), () -> "minecraft:example_recipe",
                        ValuationConfig::validateResourceId);

        builder.pop();

        builder.comment("Fluid values are expressed per bucket (1 B = 1000 mB).")
                .push("fluids");
        RENEWABLE_FLUID_BASELINE = builder
                .comment("Baseline for naturally discovered fluids supporting source renewal.")
                .defineInRange("renewableBaseline", Constants.DEFAULT_RENEWABLE_FLUID_BASELINE, 0.000001, Double.MAX_VALUE);
        NON_RENEWABLE_FLUID_BASELINE = builder
                .comment("Baseline for naturally discovered fluids without source renewal.")
                .defineInRange("nonRenewableBaseline", Constants.DEFAULT_NON_RENEWABLE_FLUID_BASELINE, 0.000001, Double.MAX_VALUE);
        BASE_FLUIDS = builder
                .comment("Hard fluid anchors, independent of natural availability. Values are per 1 B.",
                        "Format: 'namespace:fluid_id=value;techLevel' (tier optional, defaults to 1).",
                        "Use the source fluid ID; flowing variants refer to the same fluid.")
                .defineListAllowEmpty("baseFluids", List.of(), () -> "minecraft:water=0.002;1",
                        ValuationConfig::validateFluidAnchor);
        builder.pop();

        builder.push("worldgen");
        EXCLUDED_DIMENSIONS = builder
                .comment("Dimension IDs excluded from natural worldgen source discovery.",
                        "Applies to terrain, features, structures, and their crop/tree/grass source evidence.",
                        "Does not exclude items, recipes, mob loot, or explicit config anchors.",
                        "Example: [\"minecraft:the_nether\", \"minecraft:the_end\"]")
                .defineListAllowEmpty("excludedDimensions", List.of(), () -> "minecraft:the_nether",
                        ValuationConfig::validateResourceId);
        builder.pop();

        builder.comment("Percentage markups added together for each recipe's processing step.")
                .push("processing_tax");

        BASE_PROCESSING_BONUS = builder
                .comment("Markup applied to every processing step. A value of 2 means 2%.")
                .defineInRange("baseProcessingBonus", 2.0, 0.0, Double.MAX_VALUE);

        MANUAL_PROCESSING_BONUS = builder
                .comment("Additional markup when the current recipe type is manual.",
                        "Manual ingredients alone do not trigger this markup.")
                .defineInRange("manualProcessingBonus", 10.0, 0.0, Double.MAX_VALUE);

        builder.comment("Additional markup by the current recipe type's tier, independent of ingredient tiers.")
                .push("tierBonuses");
        Map<Integer, ModConfigSpec.DoubleValue> tierBonuses = new HashMap<>();
        for (int tier = 1; tier <= 5; tier++) {
            tierBonuses.put(tier, builder.defineInRange("tier" + tier, tier, 0.0, Double.MAX_VALUE));
        }
        TIER_PROCESSING_BONUSES = Map.copyOf(tierBonuses);
        builder.pop();
        builder.pop();

        builder.push("mob_loot");
        MOB_XP_VALUE_MULTIPLIER = builder
                .comment("Scales the mob loot value budget: effective kill XP * mob tier * this multiplier.")
                .defineInRange("xpValueMultiplier", Constants.DEFAULT_MOB_XP_VALUE_MULTIPLIER, 0.000001, Double.MAX_VALUE);
        builder.pop();

        SPEC = builder.build();
    }

    private static boolean validateResourceId(Object value) {
        if (!(value instanceof String id)) return false;
        int separator = id.indexOf(':');
        return separator > 0 && separator < id.length() - 1 && ResourceLocation.tryParse(id) != null;
    }

    private static boolean validateFluidAnchor(Object value) {
        if (!(value instanceof String entry)) return false;
        String[] parts = entry.split("=", -1);
        if (parts.length != 2 || !validateResourceId(parts[0])) return false;
        String[] settings = parts[1].split(";", -1);
        if (settings.length < 1 || settings.length > 2) return false;
        try {
            double price = Double.parseDouble(settings[0]);
            int tier = settings.length == 2 ? Integer.parseInt(settings[1]) : Constants.BASE_TECH_LEVEL;
            return Double.isFinite(price) && price > 0
                    && tier >= Constants.MIN_CONTRACT_TIER && tier <= Constants.MAX_CONTRACT_TIER;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static boolean validateAnchorEntry(Object obj) {
        if (obj instanceof String str) {
            String[] parts = str.split("=");
            if (parts.length == 2) {
                try {
                    String[] valParts = parts[1].split(";");
                    Double.parseDouble(valParts[0]);
                    if (valParts.length > 1) {
                        Integer.parseInt(valParts[1]);
                    }
                    return true;
                } catch (NumberFormatException e) {
                    return false;
                }
            }
        }
        return false;
    }

}
