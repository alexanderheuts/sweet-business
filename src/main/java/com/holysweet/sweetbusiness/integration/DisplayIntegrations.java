package com.holysweet.sweetbusiness.integration;

import com.holysweet.sweetbusiness.integration.create.CreateDisplayIntegration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;

public final class DisplayIntegrations {

    private DisplayIntegrations() {}

    public static void register(IEventBus modEventBus) {
        if (ModList.get().isLoaded("create")) {
            CreateDisplayIntegration.register(modEventBus);
        }
    }

    public static void notifyBlockChanged(Level level, BlockPos pos) {
        if (ModList.get().isLoaded("create")) {
            CreateDisplayIntegration.notifyGatherers(level, pos);
        }
    }
}
