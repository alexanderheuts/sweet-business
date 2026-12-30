package com.holysweet.sweetbusiness.contract;

import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record Contract(UUID id, int tier, List<DeliveryLine> lines, ContractReward reward) {

    public Contract {
        Objects.requireNonNull(id);
        Objects.requireNonNull(reward);
        lines = mergeLines(lines);
        ContractRules.validateLineCount(tier, lines.size());
    }

    public double totalValue() {
        return lines.stream().mapToDouble(DeliveryLine::value).sum();
    }

    public double deliveredValue() {
        return lines.stream().mapToDouble(line -> line.deliveredQuantity() * line.unitValue()).sum();
    }

    public double completionProgress() {
        if (isComplete()) return 1.0;
        double total = totalValue();
        if (total <= 0.0) return 0.0;
        return Math.clamp(deliveredValue() / total, 0.0, 1.0);
    }

    public double rewardValue() {
        return reward.value();
    }

    public boolean isComplete() {
        return lines.stream().allMatch(DeliveryLine::isComplete);
    }

    private static List<DeliveryLine> mergeLines(List<DeliveryLine> lines) {
        Map<ResourceLocation, DeliveryLine> merged = new LinkedHashMap<>();
        for (DeliveryLine line : lines) {
            merged.merge(line.itemId(), line, (existing, duplicate) -> new DeliveryLine(existing.itemId(),
                    Math.addExact(existing.requiredQuantity(), duplicate.requiredQuantity()),
                    Math.addExact(existing.deliveredQuantity(), duplicate.deliveredQuantity()), existing.unitValue()));
        }
        return List.copyOf(merged.values());
    }
}
