package com.holysweet.sweetbusiness.integration;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeAdapter;
import com.holysweet.sweetbusiness.evaluation.recipe.ProcessingRouteEvaluator.Settings;
import com.holysweet.sweetbusiness.integration.create.CreateProcessingSettings;
import com.holysweet.sweetbusiness.integration.create.CreateRecipeAdapter;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;

import java.util.List;

public final class RecipeIntegrations {

    private RecipeIntegrations() {}

    public static List<RecipeAdapter> adapters(ServerLevel level) {
        return ModList.get().isLoaded("create") ? List.of(new CreateRecipeAdapter(level)) : List.of();
    }
    public static Settings processingSettings() {
        return ModList.get().isLoaded("create") ? CreateProcessingSettings.capture() : Settings.EMPTY;
    }

}
