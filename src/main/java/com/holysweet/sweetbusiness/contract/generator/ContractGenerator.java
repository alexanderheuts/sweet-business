package com.holysweet.sweetbusiness.contract.generator;

import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.contract.ContractReward;
import com.holysweet.sweetbusiness.contract.DeliveryLine;
import com.holysweet.sweetbusiness.contract.generator.DeliveryGenerator.Candidate;
import com.holysweet.sweetbusiness.util.Constants;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;

public final class ContractGenerator {

    private ContractGenerator() {}

    public static ContractPlan plan(int tier, ContractGenerationSettings settings, long seed) {
        ContractRules.validateTier(tier);
        RandomGenerator random = new Random(seed);
        int lineCount = Constants.BASE_CONTRACT_LINES;
        for (int roll = 0; roll < tier; roll++) {
            if (random.nextDouble() < settings.extraLineChance() / 100.0) {
                lineCount++;
            }
        }

        var limits = settings.tier(tier);
        double rewardTarget = limits.minimumReward() == limits.maximumReward() ? limits.minimumReward()
                : random.nextDouble(limits.minimumReward(), limits.maximumReward());
        double targetValue = rewardTarget / (limits.rewardPercentage() / 100.0);
        return new ContractPlan(tier, targetValue, distributeValue(targetValue, lineCount, random), settings);
    }

    // The supplied item pool contains only items in the owner's CraftableSet.
    public static Optional<Contract> generate(UUID contractId, int tier, Map<ResourceLocation, Candidate> craftableItems,
            ContractGenerationSettings settings, ResourceLocation rewardItem, double rewardUnitValue, long seed) {
        Objects.requireNonNull(contractId);
        Objects.requireNonNull(rewardItem);
        if (!Double.isFinite(rewardUnitValue) || rewardUnitValue <= 0) {
            throw new IllegalArgumentException("Reward unit value must be finite and positive");
        }
        RandomGenerator random = new Random(seed);
        var limits = settings.tier(tier);
        double acceptableMinimum = limits.minimumReward() * Constants.CONTRACT_MIN_REWARD_MARGIN;
        List<DeliveryLine> bestLines = List.of();
        double bestDeliveryValue = 0.0;

        for (int attempt = 0; attempt < Constants.CONTRACT_MAX_GENERATION_ATTEMPTS; attempt++) {
            ContractPlan plan = plan(tier, settings, random.nextLong());
            var lines = DeliveryGenerator.generate(plan, craftableItems, random.nextLong());
            if (lines.isEmpty()) continue;

            double deliveryValue = lines.stream().mapToDouble(DeliveryLine::value).sum();
            double earnedReward = deliveryValue * (limits.rewardPercentage() / 100.0);
            if (earnedReward >= acceptableMinimum) {
                double rewardValue = Math.max(limits.minimumReward(), earnedReward);
                return buildContract(contractId, tier, lines, rewardItem, rewardUnitValue, rewardValue);
            }
            if (bestLines.isEmpty() || deliveryValue > bestDeliveryValue) {
                bestLines = lines;
                bestDeliveryValue = deliveryValue;
            }
        }
        if (bestLines.isEmpty()) return Optional.empty();
        // After exhausting retries, pay proportionally to the best attempt so small deliveries cannot claim full tier minimums.
        double fallbackReward = bestDeliveryValue * (limits.rewardPercentage() / 100.0);
        return buildContract(contractId, tier, bestLines, rewardItem, rewardUnitValue, fallbackReward);
    }

    private static Optional<Contract> buildContract(UUID contractId, int tier, List<DeliveryLine> lines,
                                                    ResourceLocation rewardItem, double rewardUnitValue,
                                                    double rewardValue) {
        double quantity = Math.max(1, Math.ceil(rewardValue / rewardUnitValue));
        if (!Double.isFinite(quantity) || quantity > Integer.MAX_VALUE
                || !Double.isFinite(quantity * rewardUnitValue)) return Optional.empty();
        var reward = new ContractReward(rewardItem, (int) quantity, rewardUnitValue);
        return Optional.of(new Contract(contractId, tier, lines, reward));
    }

    private static List<Double> distributeValue(double targetValue, int lineCount, RandomGenerator random) {
        List<Double> weights = new ArrayList<>();
        double totalWeight = 0.0;
        for (int line = 0; line < lineCount; line++) {
            double weight = random.nextDouble(Constants.CONTRACT_MIN_LINE_WEIGHT, Constants.CONTRACT_MAX_LINE_WEIGHT);
            weights.add(weight);
            totalWeight += weight;
        }

        List<Double> budgets = new ArrayList<>();
        double remainingValue = targetValue;
        for (int line = 0; line < lineCount; line++) {
            double budget = line == lineCount - 1 ? remainingValue : targetValue * weights.get(line) / totalWeight;
            budgets.add(budget);
            remainingValue -= budget;
        }
        return budgets;
    }
}
