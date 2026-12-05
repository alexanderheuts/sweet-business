package com.holysweet.sweetbusiness.discovery.simulation;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class BlockLootSimulator {

    private BlockLootSimulator() {}

    public static CompletableFuture<Map<Item, Double>> simulate(ServerLevel level, LootTable table, BlockState state,
                                              ItemStack tool, int iterations,
            DiscoveryWork work, String source) {
        return work.submit(source + " | loot context", () -> context(level, state, tool))
                .thenCompose(params -> LootSimulator.getInstance().simulate(table, params, iterations, work, source));
    }

    private static LootParams context(ServerLevel level, BlockState state, ItemStack tool) {
        return new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.BLOCK_STATE, state)
                .withParameter(LootContextParams.TOOL, tool)
                .withLuck(0.0F)
                .create(LootContextParamSets.BLOCK);
    }
}
