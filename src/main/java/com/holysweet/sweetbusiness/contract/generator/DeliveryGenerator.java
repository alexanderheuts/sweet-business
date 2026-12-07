package com.holysweet.sweetbusiness.contract.generator;

import com.holysweet.sweetbusiness.contract.DeliveryLine;
import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.ValueMath;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.random.RandomGenerator;

public final class DeliveryGenerator {

    private DeliveryGenerator() {}

    public record Candidate(ItemValuation valuation, boolean stackable) {}

    public static List<DeliveryLine> generate(ContractPlan plan,
            Map<ResourceLocation, Candidate> craftableItems, long seed) {
        RandomGenerator random = new Random(seed);
        var remainingItems = new ArrayList<>(Map.copyOf(craftableItems).entrySet().stream()
                .filter(entry -> isEligible(entry.getValue().valuation(), plan.tier()))
                .sorted(Comparator.comparing(entry -> entry.getKey().toString()))
                .toList());
        List<DeliveryLine> lines = new ArrayList<>();

        for (double budget : plan.lineBudgets()) {
            var candidates = remainingItems.stream()
                    .filter(entry -> entry.getValue().valuation().value() <= budget)
                    .toList();
            if (candidates.isEmpty()) continue;

            var selected = candidates.get(random.nextInt(candidates.size()));
            double unitValue = selected.getValue().valuation().value();
            int cap = itemCap(plan, selected.getValue(), random);
            int quantity = (int) Math.min(cap, Math.floor(budget / unitValue));
            lines.add(new DeliveryLine(selected.getKey(), quantity, unitValue));
            remainingItems.remove(selected);
        }
        return List.copyOf(lines);
    }

    private static int itemCap(ContractPlan plan, Candidate candidate, RandomGenerator random) {
        var settings = plan.settings();
        int cap = settings.tier(plan.tier()).maximumItems();
        if (!candidate.stackable()) cap = Math.max(1, cap / settings.nonStackableRatio());
        double percentage = settings.minimumCapPercentage() == settings.maximumCapPercentage()
                ? settings.minimumCapPercentage() : random.nextDouble(settings.minimumCapPercentage(), settings.maximumCapPercentage());
        return Math.max(1, (int) Math.floor(cap * (percentage / 100.0)));
    }

    private static boolean isEligible(ItemValuation valuation, int contractTier) {
        return ValueMath.isUsable(valuation.value())
                && ContractRules.isValidTier(valuation.techLevel()) && valuation.techLevel() <= contractTier;
    }
}
