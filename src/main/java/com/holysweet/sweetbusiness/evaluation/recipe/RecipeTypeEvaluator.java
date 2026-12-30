package com.holysweet.sweetbusiness.evaluation.recipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RecipeTypeEvaluator {

    private RecipeTypeEvaluator() {}

    public enum TierSource {
        OVERRIDE,
        INTEGRATION,
        NAMESPACE,
        GLOBAL_DEFAULT
    }

    /**
     * Immutable processing properties resolved for a recipe type or route.
     * matchedRule identifies the rule that supplied both tier and processing type.
     */
    public record RecipeTypeProperties(int techTier, TierSource source, String matchedRule, boolean isManual) {}

    public record Settings(RecipeTypeProperties globalDefault,
                           Map<String, RecipeTypeProperties> namespaceDefaults,
                           Map<ResourceLocation, RecipeTypeProperties> typeOverrides) {
        public Settings {
            namespaceDefaults = Map.copyOf(namespaceDefaults);
            typeOverrides = Map.copyOf(typeOverrides);
        }
    }

    public static Map<RecipeType<?>, RecipeTypeProperties> evaluate(
            Map<RecipeType<?>, ResourceLocation> discoveredTypes, Settings settings) {
        Map<RecipeType<?>, RecipeTypeProperties> resolved = new HashMap<>();
        discoveredTypes.forEach((type, id) -> resolved.put(type, settings.typeOverrides().getOrDefault(id,
                settings.namespaceDefaults().getOrDefault(id.getNamespace(), settings.globalDefault()))));
        return Map.copyOf(resolved);
    }

    public static Map<String, RecipeTypeProperties> parseNamespaceRules(List<? extends String> entries) {
        Map<String, RecipeTypeProperties> defaults = new HashMap<>();
        for (String entry : entries) {
            String[] parts = entry.split(":", -1);
            defaults.put(parts[0], parseProperties(parts, 1, TierSource.NAMESPACE, parts[0]));
        }
        return Map.copyOf(defaults);
    }

    public static Map<ResourceLocation, RecipeTypeProperties> parseTypeRules(List<? extends String> entries,
                                                                           TierSource source, String rulePrefix) {
        Map<ResourceLocation, RecipeTypeProperties> rules = new HashMap<>();
        for (String entry : entries) {
            String[] parts = entry.split(":", -1);
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(parts[0], parts[1]);
            rules.put(id, parseProperties(parts, 2, source, rulePrefix + id));
        }
        return Map.copyOf(rules);
    }

    public static RecipeTypeProperties parseProperties(String[] parts, int tierIndex,
                                                       TierSource source, String matchedRule) {
        return new RecipeTypeProperties(Integer.parseInt(parts[tierIndex]), source, matchedRule,
                "manual".equals(parts[tierIndex + 1]));
    }
}
