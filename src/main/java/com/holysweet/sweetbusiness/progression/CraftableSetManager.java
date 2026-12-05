package com.holysweet.sweetbusiness.progression;

import com.holysweet.sweetbusiness.recipe.RecipeIndex;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CraftableSetManager {

    private static final CraftableSetManager INSTANCE = new CraftableSetManager();

    private final Map<UUID, Set<ResourceLocation>> craftableSets = new HashMap<>();

    private CraftableSetManager() {}

    public static CraftableSetManager getInstance() {
        return INSTANCE;
    }

    public Set<ResourceLocation> getCraftableItems(MinecraftServer server, UUID ownerId) {
        ItemLedger ledger = LedgerSavedData.get(server).getLedger(ownerId);
        Set<ResourceLocation> cachedItems = craftableSets.get(ownerId);
        if (cachedItems != null && !ledger.isDirty()) return cachedItems;

        RecipeIndex index = RecipeIndex.getInstance();
        Set<ResourceLocation> items = CraftableSetCalculator.calculate(ledger.getDiscoveredItems(), index, index::getRequirements);
        craftableSets.put(ownerId, items);
        ledger.markClean();
        return items;
    }

    public void invalidateAll(MinecraftServer server) {
        clear();
        LedgerSavedData.get(server).markLedgersDirty();
    }

    public void clear() {
        craftableSets.clear();
    }

}
