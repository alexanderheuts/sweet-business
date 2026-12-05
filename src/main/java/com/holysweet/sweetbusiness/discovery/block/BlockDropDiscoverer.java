package com.holysweet.sweetbusiness.discovery.block;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.simulation.BlockLootSimulator;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class BlockDropDiscoverer {

    private static final int ITERATIONS = 100;

    /**
     * Discovers the drops for a block, simulating a baseline Netherite Pickaxe.
     */
    public static CompletableFuture<Map<Item, Double>> getAverageDrops(ServerLevel level, Block block, DiscoveryWork work) {
        String source = BuiltInRegistries.BLOCK.getKey(block) + " | " + block.getLootTable().location();
        return work.submit("block", source + " | block loot table", () ->
                level.getServer().reloadableRegistries().getLootTable(block.getLootTable()))
                .thenCompose(table -> BlockLootSimulator.simulate(level, table, block.defaultBlockState(),
                        new ItemStack(Items.NETHERITE_PICKAXE), ITERATIONS, work, source));
    }
}
