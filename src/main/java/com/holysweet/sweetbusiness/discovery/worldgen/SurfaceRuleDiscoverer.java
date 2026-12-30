package com.holysweet.sweetbusiness.discovery.worldgen;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;

import java.util.HashSet;
import java.util.Set;

public final class SurfaceRuleDiscoverer {

    private SurfaceRuleDiscoverer() {}

    public record DiscoveryResult(Set<BlockState> states, Set<String> failures) {
        public DiscoveryResult {
            states = Set.copyOf(states);
            failures = Set.copyOf(failures);
        }
    }

    public static DiscoveryResult discover(RegistryAccess registries, SurfaceRules.RuleSource source,
                                           Set<ResourceLocation> biomes) {
        Discovery discovery = new Discovery(registries.createSerializationContext(JsonOps.INSTANCE));
        try {
            var rule = SurfaceRules.RuleSource.CODEC.encodeStart(discovery.ops, source).getOrThrow().getAsJsonObject();
            // Evaluate biome conditions separately so unused biome branches cannot supply terrain anchors.
            for (ResourceLocation biome : biomes) discovery.visit(rule, biome);
        } catch (RuntimeException | LinkageError exception) {
            discovery.failures.add(DiscoveryWork.describeFailure(exception));
        }
        return new DiscoveryResult(discovery.states, discovery.failures);
    }

    private enum Match { ALWAYS, NEVER, POSSIBLE, UNSUPPORTED }

    private static final class Discovery {
        private final DynamicOps<JsonElement> ops;
        private final Set<BlockState> states = new HashSet<>();
        private final Set<String> failures = new HashSet<>();

        private Discovery(DynamicOps<JsonElement> ops) {
            this.ops = ops;
        }

        // Return whether a later rule in the same sequence can still run.
        private boolean visit(JsonObject rule, ResourceLocation biome) {
            return switch (rule.get("type").getAsString()) {
                case "minecraft:block" -> {
                    states.add(BlockState.CODEC.parse(ops, rule.get("result_state")).getOrThrow());
                    yield false;
                }
                case "minecraft:sequence" -> {
                    boolean reachable = true;
                    for (JsonElement child : rule.getAsJsonArray("sequence")) {
                        if (!reachable) break;
                        reachable = visit(child.getAsJsonObject(), biome);
                    }
                    yield reachable;
                }
                case "minecraft:condition" -> {
                    Match match = match(rule.getAsJsonObject("if_true"), biome);
                    yield switch (match) {
                        case NEVER -> true;
                        case ALWAYS -> visit(rule.getAsJsonObject("then_run"), biome);
                        case POSSIBLE -> {
                            visit(rule.getAsJsonObject("then_run"), biome);
                            yield true;
                        }
                        case UNSUPPORTED -> true;
                    };
                }
                case "minecraft:bandlands" -> {
                    // This built-in rule uses SurfaceSystem's fixed terracotta palette.
                    Set.of(Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA,
                                    Blocks.BROWN_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.WHITE_TERRACOTTA,
                                    Blocks.LIGHT_GRAY_TERRACOTTA)
                            .forEach(block -> states.add(block.defaultBlockState()));
                    yield false;
                }
                default -> {
                    failures.add("Unsupported surface rule: " + rule.get("type").getAsString());
                    yield true;
                }
            };
        }

        private Match match(JsonObject condition, ResourceLocation biome) {
            String type = condition.get("type").getAsString();
            return switch (type) {
                case "minecraft:biome" -> {
                    boolean found = false;
                    for (JsonElement id : condition.getAsJsonArray("biome_is")) {
                        if (biome.toString().equals(id.getAsString())) found = true;
                    }
                    yield found ? Match.ALWAYS : Match.NEVER;
                }
                case "minecraft:not" -> switch (match(condition.getAsJsonObject("invert"), biome)) {
                    case ALWAYS -> Match.NEVER;
                    case NEVER -> Match.ALWAYS;
                    case POSSIBLE -> Match.POSSIBLE;
                    case UNSUPPORTED -> Match.UNSUPPORTED;
                };
                case "minecraft:noise_threshold", "minecraft:vertical_gradient", "minecraft:y_above",
                     "minecraft:water", "minecraft:temperature", "minecraft:steep", "minecraft:hole",
                     "minecraft:above_preliminary_surface", "minecraft:stone_depth" -> Match.POSSIBLE;
                default -> {
                    failures.add("Unsupported surface condition: " + type);
                    yield Match.UNSUPPORTED;
                }
            };
        }
    }
}
