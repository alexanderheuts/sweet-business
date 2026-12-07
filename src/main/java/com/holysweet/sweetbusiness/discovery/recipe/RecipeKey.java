package com.holysweet.sweetbusiness.discovery.recipe;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public record RecipeKey(ResourceLocation recipe, ResourceLocation route) {

    public static RecipeKey direct(ResourceLocation recipe) {
        return new RecipeKey(recipe, ProcessingRoute.DIRECT.id());
    }

    @Override
    public @NotNull String toString() {
        return recipe + "@" + route;
    }
}
