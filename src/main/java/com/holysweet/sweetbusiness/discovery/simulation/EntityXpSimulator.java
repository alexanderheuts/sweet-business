package com.holysweet.sweetbusiness.discovery.simulation;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.util.Statistics;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

import java.util.concurrent.CompletableFuture;

public final class EntityXpSimulator {

    private EntityXpSimulator() {}

    public static CompletableFuture<Double> simulateMedianXp(Mob mob, ServerLevel level, int iterations,
                                                              DiscoveryWork work, String source) {
        if (iterations <= 0) throw new IllegalArgumentException("XP simulation iterations must be positive");
        double[] samples = new double[iterations];
        CompletableFuture<Void> rolls = CompletableFuture.completedFuture(null);
        for (int i = 0; i < iterations; i++) {
            int index = i;
            rolls = rolls.thenCompose(ignored -> work.submit("xp_sample", source + " | XP sample", () -> {
                samples[index] = mob.getExperienceReward(level, null);
                return null;
            }));
        }
        return rolls.thenApply(ignored -> Statistics.median(samples));
    }

}
