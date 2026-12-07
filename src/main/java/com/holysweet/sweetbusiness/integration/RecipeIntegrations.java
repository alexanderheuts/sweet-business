package com.holysweet.sweetbusiness.integration;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeAdapter;
import com.holysweet.sweetbusiness.integration.create.CreateRecipeAdapter;
import net.neoforged.fml.ModList;

import java.util.List;

public final class RecipeIntegrations {

    private RecipeIntegrations() {}

    public static List<RecipeAdapter> adapters() {
        return ModList.get().isLoaded("create") ? List.of(new CreateRecipeAdapter()) : List.of();
    }
}
