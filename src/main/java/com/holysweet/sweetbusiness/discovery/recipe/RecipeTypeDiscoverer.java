package com.holysweet.sweetbusiness.discovery.recipe;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.HashMap;
import java.util.Map;

public final class RecipeTypeDiscoverer {

    private RecipeTypeDiscoverer() {}

    /** Discovers all registered recipe types and their registry IDs. */
    public static Map<RecipeType<?>, ResourceLocation> discoverRecipeTypes(MinecraftServer server) {
        var registry = server.registryAccess().registryOrThrow(Registries.RECIPE_TYPE);
        Map<RecipeType<?>, ResourceLocation> types = new HashMap<>();
        for (RecipeType<?> recipeType : registry) {
            ResourceLocation id = registry.getKey(recipeType);
            if (id != null) types.put(recipeType, id);
        }
        return Map.copyOf(types);
    }
}
