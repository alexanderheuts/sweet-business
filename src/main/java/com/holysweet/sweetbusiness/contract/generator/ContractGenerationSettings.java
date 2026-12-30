package com.holysweet.sweetbusiness.contract.generator;

import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.util.Constants;

import java.util.Map;

public record ContractGenerationSettings(double extraLineChance, int nonStackableRatio,
                                         double minimumCapPercentage, double maximumCapPercentage,
                                         Map<Integer, TierSettings> tiers) {
    public ContractGenerationSettings {
        if (!Double.isFinite(extraLineChance) || extraLineChance < 0 || extraLineChance > 100) {
            throw new IllegalArgumentException("Extra line chance must be between 0 and 100 percent");
        }
        if (nonStackableRatio < 1 || !Double.isFinite(minimumCapPercentage) || !Double.isFinite(maximumCapPercentage)
                || minimumCapPercentage <= 0 || maximumCapPercentage > 100 || minimumCapPercentage > maximumCapPercentage) {
            throw new IllegalArgumentException("Cap variance must be positive, ordered and at most 100 percent; ratio must be positive");
        }
        tiers = Map.copyOf(tiers);
        if (tiers.size() != Constants.MAX_CONTRACT_TIER) throw new IllegalArgumentException("Exactly five tier settings are required");
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            if (!tiers.containsKey(tier)) throw new IllegalArgumentException("Missing contract tier " + tier);
        }
    }

    public TierSettings tier(int tier) {
        ContractRules.validateTier(tier);
        return tiers.get(tier);
    }

    public record TierSettings(double minimumReward, double maximumReward, double rewardPercentage,
                               int maximumItems, int maximumManualItems) {
        public TierSettings {
            if (!Double.isFinite(minimumReward) || !Double.isFinite(maximumReward)
                    || minimumReward <= 0 || maximumReward < minimumReward
                    || maximumItems < 1 || maximumManualItems < 1
                    || !Double.isFinite(rewardPercentage) || rewardPercentage <= 0 || rewardPercentage > 100
                    || !Double.isFinite(maximumReward / (rewardPercentage / 100))) {
                throw new IllegalArgumentException("Invalid contract reward range, percentage or item cap");
            }
        }
    }
}
