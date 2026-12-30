package com.holysweet.sweetbusiness.contract.generator;

import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.contract.DeliveryLine;
import com.holysweet.sweetbusiness.util.Constants;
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

    public record Candidate(ItemValuation valuation, boolean stackable, int industrialFromTier) {
        public boolean isIndustrialAt(int contractTier) {
            return valuation.isBulkFarmable()
                    || (industrialFromTier >= Constants.MIN_CONTRACT_TIER && industrialFromTier <= contractTier);
        }
    }

    public static List<DeliveryLine> generate(ContractPlan plan,
            Map<ResourceLocation, Candidate> craftableItems, long seed) {
        RandomGenerator random = new Random(seed);
        var remainingItems = new ArrayList<>(Map.copyOf(craftableItems).entrySet().stream()
                .filter(entry -> isEligible(entry.getValue().valuation(), plan.tier()))
                .sorted(Comparator.comparing(entry -> entry.getKey().toString()))
                .toList());
        List<DeliveryLine> lines = new ArrayList<>();

        for (double budget : plan.lineBudgets()) {
            var affordable = remainingItems.stream()
                    .filter(entry -> entry.getValue().valuation().value() <= budget)
                    .toList();
            if (affordable.isEmpty()) continue;

            var candidates = selectCandidatesForBudget(plan, affordable, budget);
            var selected = candidates.get(random.nextInt(candidates.size()));
            double unitValue = selected.getValue().valuation().value();
            int cap = itemCap(plan, selected.getValue(), random);
            int quantity = (int) Math.min(cap, Math.floor(budget / unitValue));
            lines.add(new DeliveryLine(selected.getKey(), quantity, unitValue));
            remainingItems.remove(selected);
        }
        return List.copyOf(lines);
    }

    private static List<Map.Entry<ResourceLocation, Candidate>> selectCandidatesForBudget(
            ContractPlan plan, List<Map.Entry<ResourceLocation, Candidate>> affordable, double budget) {
        var capable = affordable.stream()
                .filter(entry -> maxLineValue(plan, entry.getValue()) >= budget)
                .toList();
        if (!capable.isEmpty()) return capable;

        double bestCapacity = affordable.stream()
                .mapToDouble(entry -> maxLineValue(plan, entry.getValue()))
                .max()
                .orElse(0.0);
        double threshold = bestCapacity * Constants.CONTRACT_MIN_REWARD_MARGIN;
        return affordable.stream()
                .filter(entry -> maxLineValue(plan, entry.getValue()) >= threshold)
                .toList();
    }

    private static double maxLineValue(ContractPlan plan, Candidate candidate) {
        return (double) baseItemCap(plan, candidate) * candidate.valuation().value();
    }

    private static int baseItemCap(ContractPlan plan, Candidate candidate) {
        var settings = plan.settings();
        var tier = settings.tier(plan.tier());
        int cap = candidate.isIndustrialAt(plan.tier()) ? tier.maximumItems() : tier.maximumManualItems();
        if (!candidate.stackable()) cap = Math.max(1, cap / settings.nonStackableRatio());
        return cap;
    }

    private static int itemCap(ContractPlan plan, Candidate candidate, RandomGenerator random) {
        var settings = plan.settings();
        int cap = baseItemCap(plan, candidate);
        double percentage = settings.minimumCapPercentage() == settings.maximumCapPercentage()
                ? settings.minimumCapPercentage()
                : random.nextDouble(settings.minimumCapPercentage(), settings.maximumCapPercentage());
        return Math.max(1, (int) Math.floor(cap * (percentage / 100.0)));
    }

    private static boolean isEligible(ItemValuation valuation, int contractTier) {
        return ValueMath.isUsable(valuation.value())
                && ContractRules.isValidTier(valuation.techLevel()) && valuation.techLevel() <= contractTier;
    }
}
