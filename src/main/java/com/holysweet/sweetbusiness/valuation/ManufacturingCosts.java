package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.util.Constants;

import java.util.Map;

public record ManufacturingCosts(Map<Integer, EconomyResult> tiers) {

    public ManufacturingCosts {
        tiers = Map.copyOf(tiers);
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            if (!tiers.containsKey(tier)) throw new IllegalArgumentException("Missing manufacturing tier " + tier);
        }
        tiers.keySet().forEach(ManufacturingCosts::validateTier);
    }

    public EconomyResult atTier(int tier) {
        validateTier(tier);
        return tiers.get(tier);
    }

    public static void validateTier(int tier) {
        if (tier < Constants.MIN_CONTRACT_TIER || tier > Constants.MAX_CONTRACT_TIER) {
            throw new IllegalArgumentException("Manufacturing tier must be between 1 and 5");
        }
    }
}
