package com.holysweet.sweetbusiness.discovery.block;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.simulation.BlockLootSimulator;
import com.holysweet.sweetbusiness.util.Constants;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class BlockDropDiscoverer {

    public record DiscoveryResult(Map<Item, Double> expectedDrops, @Nullable String failure) {
        public DiscoveryResult {
            expectedDrops = Map.copyOf(expectedDrops);
        }
    }

    /**
     * Discovers the drops for a block, simulating a baseline Netherite Pickaxe.
     */
    public static CompletableFuture<DiscoveryResult> getAverageDrops(ServerLevel level, Block block, DiscoveryWork work) {
        String source = BuiltInRegistries.BLOCK.getKey(block) + " | " + block.getLootTable().location();
        return work.submit("block", source + " | block loot table", () ->
                        level.getServer().reloadableRegistries().getLootTable(block.getLootTable()))
                .thenCompose(table -> BlockLootSimulator.simulate(level, table, block.defaultBlockState(),
                        new ItemStack(Items.NETHERITE_PICKAXE), Constants.BLOCK_LOOT_SIMULATION_ITERATIONS, work, source))
                .thenApply(drops -> new DiscoveryResult(drops, null))
                .exceptionally(exception -> new DiscoveryResult(Map.of(), DiscoveryWork.describeFailure(exception)));
    }
}
