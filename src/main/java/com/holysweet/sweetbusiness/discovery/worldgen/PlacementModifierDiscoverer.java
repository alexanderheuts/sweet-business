package com.holysweet.sweetbusiness.discovery.worldgen;

import com.mojang.serialization.JsonOps;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.RarityFilter;

public final class PlacementModifierDiscoverer {

    private PlacementModifierDiscoverer() {}

    // Codecs expose the private placement parameters without reflection or random sampling.
    public static IntProvider countProvider(CountPlacement placement) {
        var json = CountPlacement.CODEC.codec().encodeStart(JsonOps.INSTANCE, placement).getOrThrow().getAsJsonObject();
        return IntProvider.CODEC.parse(JsonOps.INSTANCE, json.get("count")).getOrThrow();
    }

    public static int rarityChance(RarityFilter filter) {
        return RarityFilter.CODEC.codec().encodeStart(JsonOps.INSTANCE, filter).getOrThrow()
                .getAsJsonObject().get("chance").getAsInt();
    }

    public static boolean canPlace(PlacedFeature feature) {
        for (var modifier : feature.placement()) {
            if (modifier instanceof CountPlacement count && countProvider(count).getMaxValue() <= 0) return false;
            if (modifier instanceof RarityFilter rarity && rarityChance(rarity) <= 0) return false;
        }
        return true;
    }
}
