package com.holysweet.sweetbusiness.discovery.worldgen;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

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

    public static CompletableFuture<DiscoveryResult> discoverFeatures(RegistryAccess registries,
            List<ServerLevel> levels, DiscoveryWork work) {
        var biomeRegistry = registries.registryOrThrow(Registries.BIOME);
        var featureRegistry = registries.registryOrThrow(Registries.PLACED_FEATURE);
        Map<PlacedFeature, List<ResourceLocation>> featureBiomes = new HashMap<>();
        Map<ResourceLocation, Set<String>> failures = new HashMap<>();
        int[] totalBiomes = {0};
        return work.forEach(levels, level -> {
            ResourceLocation dimension = level.dimension().location();
            ChunkGenerator generator = level.getChunkSource().getGenerator();
            return work.submit(dimension + " | possible biomes", () -> generator.getBiomeSource().possibleBiomes())
                    .thenCompose(biomes -> work.forEach(biomes, biome -> work.submit("biome",
                            dimension + " | " + biome.unwrapKey().map(key -> key.location().toString()).orElse("unregistered biome"), () -> {
                        ResourceLocation biomeId = biomeRegistry.getKey(biome.value());
                        if (biomeId == null) {
                            failures.computeIfAbsent(dimension, ignored -> new HashSet<>()).add("Unregistered generator biome");
                            return null;
                        }
                        totalBiomes[0]++;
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
                                            featureRegistry.getKey(feature) + ": " + DiscoveryWork.describeFailure(exception));
                                }
                            }
                        }
                        return null;
                    }))).exceptionally(exception -> {
                        failures.computeIfAbsent(dimension, ignored -> new HashSet<>()).add(DiscoveryWork.describeFailure(exception));
                        return null;
                    });
        }).thenApply(ignored -> new DiscoveryResult(totalBiomes[0], featureBiomes, failures));
    }

    @SuppressWarnings("deprecation")
    private static BiomeGenerationSettings generationSettings(ChunkGenerator generator, Holder<Biome> biome) {
        // Flat and custom generators may replace the biome's registered feature settings.
        return generator.getBiomeGenerationSettings(biome);
    }
}
