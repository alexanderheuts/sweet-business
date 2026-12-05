package com.holysweet.sweetbusiness.discovery.worldgen;

import net.minecraft.core.registries.Registries;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

public final class WorldGenDiscoverer {

    private WorldGenDiscoverer() {}

    public record DiscoveryResult(int totalBiomes, Map<PlacedFeature, List<ResourceLocation>> featureBiomes,
                                  Map<ResourceLocation, Set<String>> failures) {
        public DiscoveryResult {
            Map<PlacedFeature, List<ResourceLocation>> snapshot = new HashMap<>();
            featureBiomes.forEach((feature, biomes) -> snapshot.put(feature, List.copyOf(biomes)));
            featureBiomes = Map.copyOf(snapshot);
            Map<ResourceLocation, Set<String>> failureSnapshot = new HashMap<>();
            failures.forEach((dimension, reasons) -> failureSnapshot.put(dimension, Set.copyOf(reasons)));
            failures = Map.copyOf(failureSnapshot);
        }
    }

    public static DiscoveryResult discoverFeatures(RegistryAccess registries, List<ServerLevel> levels) {
        var biomeRegistry = registries.registryOrThrow(Registries.BIOME);
        var featureRegistry = registries.registryOrThrow(Registries.PLACED_FEATURE);
        Map<PlacedFeature, List<ResourceLocation>> featureBiomes = new HashMap<>();
        Map<ResourceLocation, Set<String>> failures = new HashMap<>();
        int totalBiomes = 0;
        for (var level : levels) {
            ResourceLocation dimension = level.dimension().location();
            ChunkGenerator generator = level.getChunkSource().getGenerator();
            try {
                for (var biome : generator.getBiomeSource().possibleBiomes()) {
                    ResourceLocation biomeId = biomeRegistry.getKey(biome.value());
                    if (biomeId == null) {
                        failures.computeIfAbsent(dimension, ignored -> new HashSet<>()).add("Unregistered generator biome");
                        continue;
                    }
                    // Count biome occurrences per dimension, matching the feature associations below.
                    totalBiomes++;
                    for (var step : generationSettings(generator, biome).features()) {
                        for (var holder : step) {
                            PlacedFeature feature = holder.value();
                            if (featureRegistry.getKey(feature) == null) continue;
                            try {
                                if (PlacementModifierDiscoverer.canPlace(feature)) {
                                    featureBiomes.computeIfAbsent(feature, key -> new ArrayList<>()).add(biomeId);
                                }
                            } catch (RuntimeException | LinkageError exception) {
                                failures.computeIfAbsent(dimension, ignored -> new HashSet<>()).add(
                                        featureRegistry.getKey(feature) + ": " + exception.getMessage());
                            }
                        }
                    }
                }
            } catch (RuntimeException | LinkageError exception) {
                failures.computeIfAbsent(dimension, ignored -> new HashSet<>()).add(
                        exception.getClass().getName() + ": " + exception.getMessage());
            }
        }
        return new DiscoveryResult(totalBiomes, featureBiomes, failures);
    }

    @SuppressWarnings("deprecation")
    private static BiomeGenerationSettings generationSettings(ChunkGenerator generator, Holder<Biome> biome) {
        // Flat and custom generators may replace the biome's registered feature settings.
        return generator.getBiomeGenerationSettings(biome);
    }
}
