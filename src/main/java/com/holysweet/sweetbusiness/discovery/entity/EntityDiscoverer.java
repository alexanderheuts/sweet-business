package com.holysweet.sweetbusiness.discovery.entity;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.simulation.EntityXpSimulator;
import com.holysweet.sweetbusiness.util.Constants;

import com.mojang.serialization.JsonOps;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.common.Tags;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class EntityDiscoverer {

    private EntityDiscoverer() {}

    public record EntityProperties(boolean hostile, boolean boss, boolean spawnsInOverworld,
                                   boolean flying, boolean swimming, double maxHealth, double medianXp,
                                   boolean hasLootTable, ResourceKey<LootTable> lootTableId, LootTable lootTable,
                                   boolean hasSpawnEgg) {}

    public record DiscoveryResult(Map<EntityType<?>, EntityProperties> properties,
                                  Map<EntityType<?>, String> failures) {
        public DiscoveryResult {
            properties = Map.copyOf(properties);
            failures = Map.copyOf(failures);
        }
    }

    private record Inspection(Mob mob, EntityProperties properties) {}

    public static CompletableFuture<DiscoveryResult> discoverEntities(MinecraftServer server, DiscoveryWork work) {
        Map<EntityType<?>, EntityProperties> properties = new HashMap<>();
        Map<EntityType<?>, String> failures = new HashMap<>();
        return work.submit("overworld spawn lookup", () -> findOverworldSpawns(server)).thenCompose(spawns ->
                work.forEach(BuiltInRegistries.ENTITY_TYPE, type -> {
                    String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
                    return work.submit("entity", id + " | entity inspection", () -> inspect(server, type, spawns, failures))
                            .thenCompose(inspection -> {
                                if (inspection == null) return CompletableFuture.completedFuture(null);
                                return EntityXpSimulator.simulateMedianXp(inspection.mob(), server.overworld(),
                                        Constants.MOB_XP_SIMULATION_ITERATIONS, work, id).thenAccept(xp -> {
                                    EntityProperties facts = inspection.properties();
                                    properties.put(type, new EntityProperties(facts.hostile(), facts.boss(),
                                            facts.spawnsInOverworld(), facts.flying(), facts.swimming(), facts.maxHealth(),
                                            xp, facts.hasLootTable(), facts.lootTableId(), facts.lootTable(), facts.hasSpawnEgg()));
                                });
                            }).exceptionally(exception -> {
                                failures.put(type, DiscoveryWork.describeFailure(exception));
                                return null;
                            });
                })).thenApply(ignored -> new DiscoveryResult(properties, failures));
    }

    private static Inspection inspect(MinecraftServer server, EntityType<?> type, Set<EntityType<?>> spawns,
                                      Map<EntityType<?>, String> failures) {
        if (type == EntityType.PLAYER) return null;
        if (!DefaultAttributes.hasSupplier(type)) {
            if (type.getCategory() != MobCategory.MISC) failures.put(type, "No registered default attributes");
            return null;
        }
        // Construct for inspection only; never add the entity to the level or finalize its spawn.
        var entity = type.create(server.overworld());
        if (entity == null) {
            failures.put(type, "Entity factory returned null");
            return null;
        }
        if (!(entity instanceof Mob mob)) return null;
        ResourceKey<LootTable> tableId = mob.getLootTable();
        LootTable table = server.reloadableRegistries().getLootTable(tableId);
        return new Inspection(mob, new EntityProperties(mob instanceof Enemy, type.is(Tags.EntityTypes.BOSSES),
                spawns.contains(type), isFlying(mob), isSwimming(mob), mob.getAttributeBaseValue(Attributes.MAX_HEALTH),
                0, hasLootDefined(table, server), tableId, table, SpawnEggItem.byId(type) != null));
    }

    private static boolean hasLootDefined(LootTable table, MinecraftServer server) {
        if (table == LootTable.EMPTY) return false;

        // Inspect the definition through its codec, without reflection or rolling conditional loot.
        var definition = LootTable.DIRECT_CODEC.encodeStart(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), table)
                .getOrThrow().getAsJsonObject();
        var pools = definition.getAsJsonArray("pools");
        return pools != null && !pools.isEmpty();
    }

    private static Set<EntityType<?>> findOverworldSpawns(MinecraftServer server) {
        Set<EntityType<?>> types = new HashSet<>();
        var biomes = server.overworld().getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
        for (var biome : biomes) {
            for (MobCategory category : MobCategory.values()) {
                for (var spawn : biome.value().getMobSettings().getMobs(category).unwrap()) {
                    types.add(spawn.type);
                }
            }
        }
        return types;
    }

    private static boolean isFlying(Mob mob) {
        return mob instanceof FlyingMob
                || mob instanceof FlyingAnimal
                || mob.getNavigation() instanceof FlyingPathNavigation
                || mob.getMoveControl() instanceof FlyingMoveControl
                // These vanilla flyers use custom movement without the standard flight markers.
                || mob instanceof Blaze
                || mob instanceof Vex
                || mob instanceof EnderDragon;
    }

    private static boolean isSwimming(Mob mob) {
        return mob instanceof WaterAnimal
                || mob.getNavigation() instanceof WaterBoundPathNavigation
                || mob.getNavigation() instanceof AmphibiousPathNavigation
                || mob.getMoveControl() instanceof SmoothSwimmingMoveControl
                // Drowned start on ground navigation and switch to their water navigator later.
                || mob instanceof Drowned;
    }
}
