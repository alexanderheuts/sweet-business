package com.holysweet.sweetbusiness.discovery.simulation;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class LootSimulator {

    private LootSimulator() {}

    /**
     * Rolls a LootTable N times and returns the average yield per item.
     */
    public static CompletableFuture<Map<Item, Double>> simulate(LootTable table, LootParams params, int iterations,
                                                                 DiscoveryWork work, String source) {
        if (iterations <= 0) throw new IllegalArgumentException("Loot simulation iterations must be positive");
        Map<Item, Integer> totals = new HashMap<>();
        CompletableFuture<Void> rolls = CompletableFuture.completedFuture(null);
        for (int i = 0; i < iterations; i++) {
            rolls = rolls.thenCompose(ignored -> work.submit("loot_roll", source + " | loot roll", () -> {
                for (ItemStack drop : table.getRandomItems(params)) {
                    if (!drop.isEmpty()) totals.merge(drop.getItem(), drop.getCount(), Integer::sum);
                }
                return null;
            }));
        }
        return rolls.thenApply(ignored -> {
            Map<Item, Double> averages = new HashMap<>();
            totals.forEach((item, amount) -> averages.put(item, (double) amount / iterations));
            return Map.copyOf(averages);
        });
    }

}
