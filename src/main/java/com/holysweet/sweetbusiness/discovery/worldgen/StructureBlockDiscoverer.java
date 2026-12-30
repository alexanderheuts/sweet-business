package com.holysweet.sweetbusiness.discovery.worldgen;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class StructureBlockDiscoverer {

    private StructureBlockDiscoverer() {}

    public record StructureSource(ResourceLocation structureId, Optional<ResourceLocation> poolId,
                                  ResourceLocation templateId, Optional<ResourceLocation> processorListId) {}

    public record DiscoveryResult(Map<Block, Set<StructureSource>> sources,
                                  Map<ResourceLocation, Set<String>> failures) {
        public DiscoveryResult {
            Map<Block, Set<StructureSource>> sourceSnapshot = new HashMap<>();
            sources.forEach((block, entries) -> sourceSnapshot.put(block, Set.copyOf(entries)));
            sources = Map.copyOf(sourceSnapshot);
            Map<ResourceLocation, Set<String>> failureSnapshot = new HashMap<>();
            failures.forEach((id, reasons) -> failureSnapshot.put(id, Set.copyOf(reasons)));
            failures = Map.copyOf(failureSnapshot);
        }
    }

    private record TemplateData(Set<BlockState> states, Set<ResourceLocation> childPools) {}
    private record PoolVisit(JsonElement reference, int depth, boolean fallback) {}

    public static CompletableFuture<DiscoveryResult> discoverBlocks(MinecraftServer server,
            List<ServerLevel> levels, DiscoveryWork work) {
        Map<Block, Set<StructureSource>> sources = new HashMap<>();
        Map<ResourceLocation, Set<String>> failures = new HashMap<>();
        Map<ResourceLocation, TemplateData> templates = new HashMap<>();
        Map<ResourceLocation, Structure> available = new HashMap<>();
        if (!server.getWorldData().worldGenOptions().generateStructures()) {
            return CompletableFuture.completedFuture(new DiscoveryResult(sources, failures));
        }
        var structures = server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        return work.forEach(levels, level -> work.submit("dimension", level.dimension().location() + " | structure sets", () -> {
            Set<ResourceLocation> biomes = new HashSet<>();
            level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes().forEach(biome ->
                    biome.unwrapKey().ifPresent(key -> biomes.add(key.location())));
            for (var set : level.getChunkSource().getGeneratorState().possibleStructureSets()) {
                for (var entry : set.value().structures()) {
                    if (entry.weight() <= 0) continue;
                    Structure structure = entry.structure().value();
                    if (structure.biomes().stream().noneMatch(biome ->
                            biome.unwrapKey().map(key -> biomes.contains(key.location())).orElse(false))) continue;
                    ResourceLocation id = structures.getKey(structure);
                    if (id != null) available.putIfAbsent(id, structure);
                }
            }
            return null;
        })).thenCompose(ignored -> work.forEach(available.entrySet(), entry -> {
            StructureDiscovery discovery = new StructureDiscovery(server, entry.getKey(), sources, templates);
            return discovery.discover(entry.getValue(), work).thenAccept(unused -> {
                if (!discovery.failures.isEmpty()) failures.put(entry.getKey(), discovery.failures);
            });
        })).thenApply(ignored -> new DiscoveryResult(sources, failures));
    }

    private static final class StructureDiscovery {
        private final MinecraftServer server;
        private final ResourceLocation structureId;
        private final DynamicOps<JsonElement> ops;
        private final Map<Block, Set<StructureSource>> sources;
        private final Map<ResourceLocation, TemplateData> templates;
        private final Set<String> failures = new HashSet<>();
        private final ArrayDeque<PoolVisit> pending = new ArrayDeque<>();
        private final Set<PoolVisit> visited = new HashSet<>();
        private record ElementWork(String detail, Runnable action) {}
        private final ArrayDeque<ElementWork> elements = new ArrayDeque<>();
        private int maxDepth;

        private StructureDiscovery(MinecraftServer server, ResourceLocation structureId,
                                   Map<Block, Set<StructureSource>> sources, Map<ResourceLocation, TemplateData> templates) {
            this.server = server;
            this.structureId = structureId;
            this.ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            this.sources = sources;
            this.templates = templates;
        }

        private CompletableFuture<Void> discover(Structure structure, DiscoveryWork work) {
            return work.submit("structure", structureId + " | structure definition", () -> {
                if (!(structure instanceof JigsawStructure)) {
                    failures.add("Unsupported non-jigsaw structure: " + structure.getClass().getName());
                    return null;
                }
                try {
                    JsonObject definition = Structure.DIRECT_CODEC.encodeStart(ops, structure).getOrThrow().getAsJsonObject();
                    maxDepth = definition.get("size").getAsInt();
                    if (definition.has("pool_aliases") && !definition.getAsJsonArray("pool_aliases").isEmpty()) {
                        failures.add("Pool aliases are not supported; aliased branches may be incomplete");
                    }
                    pending.add(new PoolVisit(definition.get("start_pool"), 0, false));
                } catch (RuntimeException | LinkageError exception) {
                    fail("Structure " + structureId, exception);
                }
                return null;
            }).thenCompose(ignored -> discoverNext(work));
        }

        private CompletableFuture<Void> discoverNext(DiscoveryWork work) {
            if (!elements.isEmpty()) {
                ElementWork element = elements.removeFirst();
                return work.submit("structure_element", structureId + " | " + element.detail(), () -> {
                    try {
                        element.action().run();
                    } catch (RuntimeException | LinkageError exception) {
                        fail(element.detail(), exception);
                    }
                    return null;
                }).thenCompose(ignored -> discoverNext(work));
            }
            if (pending.isEmpty()) return CompletableFuture.completedFuture(null);
            PoolVisit visit = pending.removeFirst();
            String pool = referenceId(visit.reference()).map(ResourceLocation::toString)
                    .orElse("inline pool at depth " + visit.depth());
            return work.submit("structure_pool", structureId + " | pool " + pool, () -> {
                if (visited.add(visit)) {
                    try {
                        discoverPool(visit);
                    } catch (RuntimeException | LinkageError exception) {
                        fail("Pool " + visit.reference(), exception);
                    }
                }
                return null;
            }).thenCompose(ignored -> discoverNext(work));
        }

        private void discoverPool(PoolVisit visit) {
            Optional<ResourceLocation> poolId = referenceId(visit.reference());
            if (poolId.filter(id -> id.equals(ResourceLocation.withDefaultNamespace("empty"))).isPresent()) return;
            JsonObject definition;
            if (poolId.isPresent()) {
                var pool = server.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL)
                        .getOptional(poolId.get()).orElseThrow(() -> new IllegalStateException("Missing pool: " + poolId.get()));
                definition = StructureTemplatePool.DIRECT_CODEC.encodeStart(ops, pool).getOrThrow().getAsJsonObject();
            } else {
                definition = visit.reference().getAsJsonObject();
            }

            // At the depth limit, jigsaw expansion can use fallback pieces but not ordinary child pieces.
            boolean allowElements = visit.depth() == 0 || visit.depth() < maxDepth || visit.fallback();
            if (allowElements) {
                for (JsonElement element : definition.getAsJsonArray("elements")) {
                    JsonObject weighted = element.getAsJsonObject();
                    if (weighted.get("weight").getAsInt() <= 0) continue;
                    JsonObject child = weighted.getAsJsonObject("element");
                    String detail = child.has("location") ? child.get("location").getAsString()
                            : child.get("element_type").getAsString();
                    elements.add(new ElementWork("pool " + poolId + " | " + detail,
                            () -> discoverElement(child, poolId.orElse(null), visit.depth())));
                }
            }
            elements.add(new ElementWork("pool fallback " + poolId,
                    () -> pending.add(new PoolVisit(definition.get("fallback"), visit.depth(), true))));
        }

        private void discoverElement(JsonObject element, @Nullable ResourceLocation poolId, int depth) {
            String type = element.get("element_type").getAsString();
            switch (type) {
                case "minecraft:single_pool_element", "minecraft:legacy_single_pool_element" ->
                        discoverTemplate(element, poolId, depth);
                case "minecraft:list_pool_element" -> element.getAsJsonArray("elements")
                        .forEach(child -> discoverElement(child.getAsJsonObject(), poolId, depth));
                case "minecraft:feature_pool_element" -> {
                    PlacedFeature feature = PlacedFeature.CODEC.parse(ops, element.get("feature")).getOrThrow().value();
                    var discovered = BlockPlacementDiscoverer.discoverFeatureBlocks(server.registryAccess(), feature);
                    failures.addAll(discovered.failures());
                    StructureSource source = new StructureSource(structureId, Optional.ofNullable(poolId),
                            ResourceLocation.withDefaultNamespace("feature_pool_element"), Optional.empty());
                    discovered.blocks().forEach(block -> {
                        if (!block.defaultBlockState().isAir() && block != Blocks.JIGSAW && block != Blocks.STRUCTURE_BLOCK) {
                            sources.computeIfAbsent(block, key -> new HashSet<>()).add(source);
                        }
                    });
                }
                case "minecraft:empty_pool_element" -> { }
                default -> failures.add("Unsupported structure pool element: " + type);
            }
        }

        private void discoverTemplate(JsonObject element, @Nullable ResourceLocation poolId, int depth) {
            ResourceLocation templateId = ResourceLocation.parse(element.get("location").getAsString());
            TemplateData template = templates.computeIfAbsent(templateId, id -> readTemplate(server, id));
            JsonElement processorReference = element.get("processors");
            Optional<ResourceLocation> processorId = referenceId(processorReference);
            JsonElement processors = processorReference;
            if (processorId.isPresent()) {
                var list = server.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST)
                        .getOptional(processorId.get())
                        .orElseThrow(() -> new IllegalStateException("Missing processor list: " + processorId.get()));
                processors = StructureProcessorType.DIRECT_CODEC.encodeStart(ops, list).getOrThrow();
            }
            var processed = StructureProcessorDiscoverer.discoverOutputs(template.states(), processors, ops);
            processed.failures().forEach(reason -> failures.add("Template " + templateId + ": " + reason));
            StructureSource source = new StructureSource(structureId, Optional.ofNullable(poolId), templateId, processorId);
            processed.states().forEach(state -> {
                if (!state.isAir() && !state.is(Blocks.JIGSAW) && !state.is(Blocks.STRUCTURE_BLOCK)) {
                    sources.computeIfAbsent(state.getBlock(), key -> new HashSet<>()).add(source);
                }
            });
            if (depth < maxDepth) {
                template.childPools().forEach(pool -> pending.add(new PoolVisit(new JsonPrimitive(pool.toString()),
                        depth + 1, false)));
            }
        }

        private void fail(String source, Throwable exception) {
            failures.add(source + ": " + DiscoveryWork.describeFailure(exception));
        }
    }

    private static Optional<ResourceLocation> referenceId(JsonElement reference) {
        return reference.isJsonPrimitive()
                ? Optional.of(ResourceLocation.parse(reference.getAsString())) : Optional.empty();
    }

    private static TemplateData readTemplate(MinecraftServer server, ResourceLocation id) {
        var template = server.getStructureManager().get(id)
                .orElseThrow(() -> new IllegalStateException("Missing structure template: " + id));
        // Saving to an in-memory tag exposes every palette without selecting one randomly or placing blocks.
        CompoundTag data = template.save(new CompoundTag());
        ListTag blocks = data.getList("blocks", Tag.TAG_COMPOUND);
        Set<BlockState> states = new HashSet<>();
        Set<ResourceLocation> childPools = new HashSet<>();
        if (data.contains("palettes", Tag.TAG_LIST)) {
            ListTag palettes = data.getList("palettes", Tag.TAG_LIST);
            for (int i = 0; i < palettes.size(); i++) collectStates(palettes.getList(i), blocks, states, childPools);
        } else {
            collectStates(data.getList("palette", Tag.TAG_COMPOUND), blocks, states, childPools);
        }
        return new TemplateData(Set.copyOf(states), Set.copyOf(childPools));
    }

    private static void collectStates(ListTag palette, ListTag blocks, Set<BlockState> states,
                                      Set<ResourceLocation> childPools) {
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag entry = blocks.getCompound(i);
            int index = entry.getInt("state");
            if (index < 0 || index >= palette.size()) throw new IllegalStateException("Invalid template palette index: " + index);
            BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(index));
            states.add(state);
            if (state.is(Blocks.JIGSAW)) {
                CompoundTag nbt = entry.getCompound("nbt");
                if (nbt.contains("pool", Tag.TAG_STRING)) {
                    childPools.add(ResourceLocation.parse(nbt.getString("pool")));
                }
            }
        }
    }
}
