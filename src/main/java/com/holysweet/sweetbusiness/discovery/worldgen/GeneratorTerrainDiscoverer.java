package com.holysweet.sweetbusiness.discovery.worldgen;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class GeneratorTerrainDiscoverer {

    private GeneratorTerrainDiscoverer() {}

    public record TerrainSource(ResourceLocation dimension, String kind) {}

    public record DiscoveryResult(Map<Block, Set<TerrainSource>> sources, Map<ResourceLocation, Set<String>> failures) {
        public DiscoveryResult {
            Map<Block, Set<TerrainSource>> sourceSnapshot = new HashMap<>();
            sources.forEach((block, entries) -> sourceSnapshot.put(block, Set.copyOf(entries)));
            sources = Map.copyOf(sourceSnapshot);
            Map<ResourceLocation, Set<String>> failureSnapshot = new HashMap<>();
            failures.forEach((dimension, reasons) -> failureSnapshot.put(dimension, Set.copyOf(reasons)));
            failures = Map.copyOf(failureSnapshot);
        }
    }

    public static CompletableFuture<DiscoveryResult> discoverTerrain(RegistryAccess registries, List<ServerLevel> levels,
                                                                     DiscoveryWork work) {
        Map<Block, Set<TerrainSource>> sources = new HashMap<>();
        Map<ResourceLocation, Set<String>> failures = new HashMap<>();
        return work.forEach(levels, level -> work.submit("dimension", level.dimension().location().toString(), () -> {
            ResourceLocation dimension = level.dimension().location();
            var generator = level.getChunkSource().getGenerator();
            try {
                if (generator instanceof NoiseBasedChunkGenerator noise) {
                    var settings = noise.generatorSettings().value();
                    if (settings.noiseSettings().height() <= 0) return null;
                    if (settings.noiseRouter().finalDensity().maxValue() > 0) {
                        addSource(sources, settings.defaultBlock(), dimension, "default_block");
                        Set<ResourceLocation> biomes = new HashSet<>();
                        noise.getBiomeSource().possibleBiomes().forEach(biome ->
                                biome.unwrapKey().ifPresent(key -> biomes.add(key.location())));
                        var surface = SurfaceRuleDiscoverer.discover(registries, settings.surfaceRule(), biomes);
                        surface.states().forEach(state -> addSource(sources, state, dimension, "surface_rule"));
                        if (!surface.failures().isEmpty()) failures.put(dimension, surface.failures());
                    }
                    if (settings.seaLevel() > settings.noiseSettings().minY()
                            && settings.noiseRouter().finalDensity().minValue() <= 0) {
                        addSource(sources, settings.defaultFluid(), dimension, "default_fluid");
                    }
                } else if (generator instanceof FlatLevelSource flat) {
                    for (var layer : flat.settings().getLayersInfo()) {
                        if (layer.getHeight() > 0) addSource(sources, layer.getBlockState(), dimension, "flat_layer");
                    }
                } else {
                    failures.put(dimension, Set.of("Unsupported terrain generator: " + generator.getClass().getName()));
                }
            } catch (RuntimeException | LinkageError exception) {
                Set<String> reasons = new HashSet<>(failures.getOrDefault(dimension, Set.of()));
                reasons.add(exception.getClass().getName() + ": " + exception.getMessage());
                failures.put(dimension, reasons);
            }
            return null;
        })).thenApply(ignored -> new DiscoveryResult(sources, failures));
    }

    private static void addSource(Map<Block, Set<TerrainSource>> sources, BlockState state,
                                  ResourceLocation dimension, String kind) {
        if (!state.isAir()) {
            sources.computeIfAbsent(state.getBlock(), ignored -> new HashSet<>()).add(new TerrainSource(dimension, kind));
        }
    }
}
