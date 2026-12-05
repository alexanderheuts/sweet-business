package com.holysweet.sweetbusiness.discovery.block;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.simulation.BlockLootSimulator;
import com.holysweet.sweetbusiness.util.Constants;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TallGrassBlock;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class GrassDropDiscoverer {

    private GrassDropDiscoverer() {}

    public record DiscoveryResult(Map<Block, Map<Item, Double>> expectedDrops, Map<Block, String> failures) {
        public DiscoveryResult {
            Map<Block, Map<Item, Double>> snapshot = new HashMap<>();
            expectedDrops.forEach((block, drops) -> snapshot.put(block, Map.copyOf(drops)));
            expectedDrops = Map.copyOf(snapshot);
            failures = Map.copyOf(failures);
        }
    }

    public static CompletableFuture<DiscoveryResult> discoverDrops(ServerLevel level, Set<Block> generatedBlocks,
                                                                   DiscoveryWork work) {
        Map<Block, Map<Item, Double>> drops = new HashMap<>();
        Map<Block, String> failures = new HashMap<>();
        return work.forEach(generatedBlocks, block -> {
            if (!isGrass(block)) return CompletableFuture.completedFuture(null);
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            return work.submit(id + " | grass loot table", () ->
                    level.getServer().reloadableRegistries().getLootTable(block.getLootTable()))
                    .thenCompose(table -> BlockLootSimulator.simulate(level, table, block.defaultBlockState(),
                            ItemStack.EMPTY, Constants.GRASS_LOOT_SIMULATION_ITERATIONS, work, id))
                    .thenAccept(result -> drops.put(block, result)).exceptionally(exception -> {
                        failures.put(block, DiscoveryWork.describeFailure(exception));
                        return null;
                    });
        }).thenApply(ignored -> new DiscoveryResult(drops, failures));
    }

    private static boolean isGrass(Block block) {
        return block instanceof TallGrassBlock || block == Blocks.TALL_GRASS || block == Blocks.LARGE_FERN;
    }

}
