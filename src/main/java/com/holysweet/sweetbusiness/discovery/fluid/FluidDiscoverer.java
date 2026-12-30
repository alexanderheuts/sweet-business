package com.holysweet.sweetbusiness.discovery.fluid;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.worldgen.BlockPlacementDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.GeneratorTerrainDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.StructureBlockDiscoverer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class FluidDiscoverer {

    private FluidDiscoverer() {}

    public record NaturalSource(ResourceLocation dimension, String detail, @Nullable Boolean supportsSourceRenewal) {}

    public record FluidProperties(@Nullable Item bucket, Set<NaturalSource> sources) {
        public FluidProperties {
            sources = Set.copyOf(sources);
        }
    }

    public record DiscoveryResult(Map<Fluid, FluidProperties> fluids, Map<Fluid, Set<String>> failures) {
        public DiscoveryResult {
            fluids = Map.copyOf(fluids);
            Map<Fluid, Set<String>> snapshot = new HashMap<>();
            failures.forEach((fluid, reasons) -> snapshot.put(fluid, Set.copyOf(reasons)));
            failures = Map.copyOf(snapshot);
        }
    }

    public static Fluid sourceFluid(Fluid fluid) {
        return fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
    }

    public static DiscoveryResult discover(List<ServerLevel> levels,
                                           GeneratorTerrainDiscoverer.DiscoveryResult terrain,
                                           BlockPlacementDiscoverer.DiscoveryResult placements,
                                           StructureBlockDiscoverer.DiscoveryResult structures) {
        Map<Fluid, Set<NaturalSource>> sources = new HashMap<>();
        Map<Fluid, Set<String>> failures = new HashMap<>();
        for (var level : levels) {
            Set<ResourceLocation> biomes = new HashSet<>();
            level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes().forEach(biome ->
                    biome.unwrapKey().ifPresent(key -> biomes.add(key.location())));
            terrain.sources().forEach((block, entries) -> entries.stream()
                    .filter(entry -> entry.dimension().equals(level.dimension().location()))
                    .forEach(entry -> addSource(block, level, entry.kind(), sources, failures)));
            placements.sources().forEach((block, entries) -> entries.stream()
                    .filter(entry -> entry.biomes().stream().anyMatch(biomes::contains))
                    .forEach(entry -> addSource(block, level, entry.placedFeatureId().toString(), sources, failures)));
            var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            structures.sources().forEach((block, entries) -> entries.forEach(entry -> {
                var structure = registry.get(entry.structureId());
                if (structure != null && structure.biomes().stream().anyMatch(biome ->
                        biome.unwrapKey().map(key -> biomes.contains(key.location())).orElse(false))) {
                    addSource(block, level, entry.structureId().toString(), sources, failures);
                }
            }));
        }

        Map<Fluid, FluidProperties> fluids = new HashMap<>();
        for (Fluid registered : BuiltInRegistries.FLUID) {
            Fluid fluid = sourceFluid(registered);
            if (fluid == Fluids.EMPTY || fluids.containsKey(fluid)) continue;
            Item bucket = null;
            try {
                var stack = fluid.getFluidType().getBucket(new FluidStack(fluid, FluidType.BUCKET_VOLUME));
                // Custom containers may have different capacities; only standard buckets are inferred here.
                if (stack.getItem() instanceof BucketItem item && sourceFluid(item.content) == fluid
                        && stack.getCount() == 1 && stack.getComponentsPatch().isEmpty()) bucket = item;
                else if (!stack.isEmpty()) failures.computeIfAbsent(fluid, ignored -> new HashSet<>())
                        .add("Unsupported bucket container: " + BuiltInRegistries.ITEM.getKey(stack.getItem()));
            } catch (RuntimeException | LinkageError exception) {
                addFailure(failures, fluid, exception);
            }
            fluids.put(fluid, new FluidProperties(bucket, sources.getOrDefault(fluid, Set.of())));
        }
        return new DiscoveryResult(fluids, failures);
    }

    private static void addSource(Block block, ServerLevel level, String detail,
                                  Map<Fluid, Set<NaturalSource>> sources, Map<Fluid, Set<String>> failures) {
        var state = block.defaultBlockState().getFluidState();
        if (state.isEmpty()) return;
        Fluid fluid = sourceFluid(state.getType());
        Boolean renewal = null;
        try {
            // Read the fluid's source-conversion rule without placing blocks or firing conversion events.
            renewal = fluid.canConvertToSource(fluid.defaultFluidState(), level, level.getSharedSpawnPos());
        } catch (RuntimeException | LinkageError exception) {
            addFailure(failures, fluid, exception);
        }
        sources.computeIfAbsent(fluid, ignored -> new HashSet<>()).add(
                new NaturalSource(level.dimension().location(), detail, renewal));
    }

    private static void addFailure(Map<Fluid, Set<String>> failures, Fluid fluid, Throwable exception) {
        failures.computeIfAbsent(fluid, ignored -> new HashSet<>()).add(DiscoveryWork.describeFailure(exception));
    }
}
