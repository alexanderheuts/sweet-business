package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.block.BlockDropDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.BlockPlacementDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.GeneratorTerrainDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.OreBlockDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.StructureBlockDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.WorldGenDiscoverer;
import com.holysweet.sweetbusiness.evaluation.block.TierResolver;
import com.holysweet.sweetbusiness.evaluation.worldgen.OreVolumeEvaluator;
import com.holysweet.sweetbusiness.evaluation.worldgen.TerrainClassifier;
import com.holysweet.sweetbusiness.valuation.EconomyInputs.BlockAnchors;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AnchorSource;
import com.holysweet.sweetbusiness.valuation.block.BlockDropEvaluator;
import com.holysweet.sweetbusiness.valuation.worldgen.ChunkStandardEvaluator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

final class BlockAnchorPreparer {

    private static final Logger LOGGER = LoggerFactory.getLogger(BlockAnchorPreparer.class);

    private record BlockPlan(Block block, BlockAnchors anchor) {}

    private BlockAnchorPreparer() {}

    static CompletableFuture<List<BlockAnchors>> prepareBlocks(MinecraftServer server,
            WorldGenDiscoverer.DiscoveryResult worldgen, BlockPlacementDiscoverer.DiscoveryResult placements,
            GeneratorTerrainDiscoverer.DiscoveryResult terrain, StructureBlockDiscoverer.DiscoveryResult structures,
            double terrainBaseline, DiscoveryWork work) {
        return work.submit("ore volumes and terrain anchors",
                        () -> selectBlockAnchors(server, worldgen, placements, terrain, structures, terrainBaseline))
                .thenCompose(anchors -> {
                    List<BlockAnchors> result = new ArrayList<>();
                    return work.forEach(anchors, plan -> {
                        Block block = plan.block();
                        BlockAnchors anchor = plan.anchor();
                        if (block.getLootTable() == BuiltInLootTables.EMPTY) {
                            result.add(anchor);
                            return CompletableFuture.completedFuture(null);
                        }
                        return BlockDropDiscoverer.getAverageDrops(server.overworld(), block, work).thenAccept(discovery -> {
                            if (discovery.failure() != null) {
                                LOGGER.warn("Could not simulate drops for {}: {}",
                                        BuiltInRegistries.BLOCK.getKey(block), discovery.failure());
                                result.add(anchor);
                                return;
                            }
                            result.add(new BlockAnchors(anchor.item(), anchor.value(), anchor.techLevel(), anchor.source(),
                                    BlockDropEvaluator.evaluateDropValues(anchor.value(), discovery.expectedDrops()),
                                    anchor.lootTableId()));
                        });
                    }).thenApply(ignored -> List.copyOf(result));
                });
    }

    private static List<BlockPlan> selectBlockAnchors(MinecraftServer server, WorldGenDiscoverer.DiscoveryResult worldgen,
                                                      BlockPlacementDiscoverer.DiscoveryResult placements,
                                                      GeneratorTerrainDiscoverer.DiscoveryResult terrain,
                                                      StructureBlockDiscoverer.DiscoveryResult structures,
                                                      double terrainBaseline) {
        var oreBlocks = OreBlockDiscoverer.discoverBlocks(worldgen);
        Map<Block, Set<String>> oreFeatures = new HashMap<>();
        var configuredFeatures = server.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        oreBlocks.forEach((feature, ore) -> {
            var id = configuredFeatures.getKey(feature.feature().value());
            if (id != null) ore.targetStates().forEach(state ->
                    oreFeatures.computeIfAbsent(state.getBlock(), key -> new TreeSet<>()).add(id.toString()));
        });
        var oreVolumes = OreVolumeEvaluator.evaluateVolumes(worldgen, oreBlocks);
        Map<Block, Set<String>> terrainSources = new HashMap<>();
        terrain.sources().forEach((block, sources) -> sources.forEach(source ->
                addTerrainSource(terrainSources, block, source.dimension() + " (" + source.kind() + ")")));
        placements.sources().forEach((block, sources) -> {
            if (TerrainClassifier.isBoringTerrain(block)) {
                sources.forEach(source -> addTerrainSource(terrainSources, block, source.placedFeatureId().toString()));
            }
        });
        structures.sources().forEach((block, sources) -> {
            if (TerrainClassifier.isBoringTerrain(block)) {
                sources.forEach(source -> addTerrainSource(terrainSources, block, source.structureId().toString()));
            }
        });
        oreVolumes.forEach((block, volume) -> {
            if (TerrainClassifier.isBoringTerrain(block)) {
                oreFeatures.getOrDefault(block, Set.of()).forEach(feature -> addTerrainSource(terrainSources, block, feature));
            }
        });
        var blockValues = ChunkStandardEvaluator.calculateAnchorValues(oreVolumes, terrainSources.keySet(), terrainBaseline);
        List<BlockPlan> blocks = new ArrayList<>();
        for (var entry : blockValues.entrySet()) {
            Block block = entry.getKey();
            if (block.asItem() == Items.AIR || !TerrainClassifier.canAnchorTerrain(block.defaultBlockState())) continue;
            boolean isTerrain = terrainSources.containsKey(block);
            String detail = String.join(";", isTerrain ? terrainSources.get(block) : oreFeatures.getOrDefault(block, Set.of()));
            AnchorSource source = new AnchorSource(isTerrain ? "terrain" : "worldgen",
                    detail.isEmpty() ? BuiltInRegistries.BLOCK.getKey(block).toString() : detail);
            blocks.add(new BlockPlan(block, new BlockAnchors(block.asItem(), entry.getValue(),
                    TierResolver.getBlockTechLevel(block.defaultBlockState()), source, Map.of(), block.getLootTable().location())));
        }
        blocks.sort(Comparator.comparing(plan -> BuiltInRegistries.BLOCK.getKey(plan.block()).toString()));
        return List.copyOf(blocks);
    }

    private static void addTerrainSource(Map<Block, Set<String>> sources, Block block, String detail) {
        if (block.asItem() != Items.AIR && TerrainClassifier.canAnchorTerrain(block.defaultBlockState())) {
            sources.computeIfAbsent(block, ignored -> new TreeSet<>()).add(detail);
        }
    }
}
