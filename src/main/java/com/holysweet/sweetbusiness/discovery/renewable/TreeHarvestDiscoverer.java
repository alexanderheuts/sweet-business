package com.holysweet.sweetbusiness.discovery.renewable;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.simulation.BlockLootSimulator;
import com.holysweet.sweetbusiness.util.Constants;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class TreeHarvestDiscoverer {

    private TreeHarvestDiscoverer() {}

    public enum HarvestMode { NORMAL, SHEARS }

    public record HarvestDrops(Map<HarvestMode, Map<Item, Double>> expectedDrops) {
        public HarvestDrops {
            Map<HarvestMode, Map<Item, Double>> snapshot = new EnumMap<>(HarvestMode.class);
            expectedDrops.forEach((mode, drops) -> snapshot.put(mode, Map.copyOf(drops)));
            expectedDrops = Map.copyOf(snapshot);
        }
    }

    public record DiscoveryResult(Map<BlockState, HarvestDrops> harvests,
                                  Map<BlockState, Map<HarvestMode, String>> failures) {
        public DiscoveryResult {
            harvests = Map.copyOf(harvests);
            Map<BlockState, Map<HarvestMode, String>> snapshot = new HashMap<>();
            failures.forEach((state, reasons) -> snapshot.put(state, Map.copyOf(reasons)));
            failures = Map.copyOf(snapshot);
        }
    }

    public static CompletableFuture<DiscoveryResult> discoverDrops(ServerLevel level, Set<BlockState> states,
                                                                   DiscoveryWork work) {
        Map<BlockState, HarvestDrops> harvests = new HashMap<>();
        Map<BlockState, Map<HarvestMode, String>> failures = new HashMap<>();
        return work.forEach(states, state -> {
            Map<HarvestMode, Map<Item, Double>> drops = new EnumMap<>(HarvestMode.class);
            Map<HarvestMode, String> reasons = new EnumMap<>(HarvestMode.class);
            return work.submit("block_state", state + " | harvest modes", () ->
                    state.getBlock() instanceof LeavesBlock || state.is(BlockTags.LEAVES)).thenCompose(leaves ->
                    discoverMode(level, state, HarvestMode.NORMAL,
                            leaves ? ItemStack.EMPTY : new ItemStack(Items.NETHERITE_AXE), drops, reasons, work)
                            .thenCompose(ignored -> leaves ? discoverMode(level, state, HarvestMode.SHEARS,
                                    new ItemStack(Items.SHEARS), drops, reasons, work)
                                    : CompletableFuture.completedFuture(null)))
                    .thenAccept(ignored -> {
                        harvests.put(state, new HarvestDrops(drops));
                        if (!reasons.isEmpty()) failures.put(state, reasons);
                    });
        }).thenApply(ignored -> new DiscoveryResult(harvests, failures));
    }

    private static CompletableFuture<Void> discoverMode(ServerLevel level, BlockState state, HarvestMode mode,
            ItemStack tool, Map<HarvestMode, Map<Item, Double>> drops, Map<HarvestMode, String> failures,
            DiscoveryWork work) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()) + " | " + state + " | " + mode;
        return work.submit(id + " | loot table", () ->
                level.getServer().reloadableRegistries().getLootTable(state.getBlock().getLootTable()))
                .thenCompose(table -> BlockLootSimulator.simulate(level, table, state, tool,
                        Constants.TREE_LOOT_SIMULATION_ITERATIONS, work, id))
                .thenAccept(result -> drops.put(mode, result)).exceptionally(exception -> {
                    failures.put(mode, DiscoveryWork.describeFailure(exception));
                    return null;
                });
    }
}
