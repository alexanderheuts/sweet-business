package com.holysweet.sweetbusiness.discovery.entity;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.entity.EntityDiscoverer.EntityProperties;
import com.holysweet.sweetbusiness.discovery.simulation.EntityLootSimulator;
import com.holysweet.sweetbusiness.util.Constants;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class EntityLootDiscoverer {

    private EntityLootDiscoverer() {}

    public record DiscoveryResult(Map<EntityType<?>, Map<Item, Double>> expectedDrops,
                                  Map<EntityType<?>, String> failures) {
        public DiscoveryResult {
            Map<EntityType<?>, Map<Item, Double>> snapshot = new HashMap<>();
            expectedDrops.forEach((type, drops) -> snapshot.put(type, Map.copyOf(drops)));
            expectedDrops = Map.copyOf(snapshot);
            failures = Map.copyOf(failures);
        }
    }

    public static CompletableFuture<DiscoveryResult> discoverLoot(MinecraftServer server,
            Map<EntityType<?>, EntityProperties> entities, DiscoveryWork work) {
        ServerLevel level = server.overworld();
        Map<EntityType<?>, Map<Item, Double>> drops = new HashMap<>();
        Map<EntityType<?>, String> failures = new HashMap<>();
        return work.submit("loot killer context", () -> new EntityLootSimulator(level)).thenCompose(simulator ->
                work.forEach(entities.entrySet(), entry -> {
                    var type = entry.getKey();
                    var properties = entry.getValue();
                    if (!properties.hasLootTable()) return CompletableFuture.completedFuture(null);
                    String id = BuiltInRegistries.ENTITY_TYPE.getKey(type) + " | " + properties.lootTableId().location();
                    return work.submit("entity", id + " | entity factory", () -> {
                        if (!(type.create(level) instanceof Mob mob)) {
                            throw new IllegalStateException("Could not construct mob for loot simulation");
                        }
                        return mob;
                    }).thenCompose(mob -> simulator.simulate(mob, properties.lootTable(),
                            Constants.MOB_LOOT_SIMULATION_ITERATIONS, work, id))
                            .thenAccept(result -> drops.put(type, result)).exceptionally(exception -> {
                                failures.put(type, DiscoveryWork.describeFailure(exception));
                                return null;
                            });
                })).thenApply(ignored -> new DiscoveryResult(drops, failures));
    }
}
