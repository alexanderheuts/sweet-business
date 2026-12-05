package com.holysweet.sweetbusiness.discovery.simulation;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class LootSimulator {

    private static final LootSimulator INSTANCE = new LootSimulator();

    private LootSimulator() {}

    public static LootSimulator getInstance() {
        return INSTANCE;
    }

    /**
     * Rolls a LootTable N times and returns the average yield per item.
     */
    public CompletableFuture<Map<Item, Double>> simulate(LootTable table, LootParams params, int iterations,
                                                          DiscoveryWork work, String source) {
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
