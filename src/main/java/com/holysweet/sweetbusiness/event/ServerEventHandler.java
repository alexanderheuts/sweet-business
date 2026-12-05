package com.holysweet.sweetbusiness.event;

import com.holysweet.sweetbusiness.command.ModCommands;
import com.holysweet.sweetbusiness.progression.CraftableSetManager;
import com.holysweet.sweetbusiness.recipe.RecipeIndex;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import com.holysweet.sweetbusiness.valuation.build.EconomyBuildManager;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public class ServerEventHandler {

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        EconomyBuildManager.getInstance().start(event.getServer());
    }

    @SubscribeEvent
    public void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            EconomyBuildManager.getInstance().rebuild(event.getPlayerList().getServer());
        }
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        EconomyBuildManager.getInstance().tick(event.getServer());
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EconomyBuildManager.getInstance().notifyJoiningPlayer(player);
        }
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        EconomyBuildManager.getInstance().stop(event.getServer());
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        EconomyBuildManager.getInstance().stop(event.getServer());
        CraftableSetManager.getInstance().clear();
        RecipeIndex.clear();
        ValuationEngine.getInstance().clear();
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        ModCommands.register(event.getDispatcher(), event.getBuildContext());
    }
}
