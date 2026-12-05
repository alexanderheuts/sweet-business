package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.util.Constants;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ManufacturingCostCalculator {

    private ManufacturingCostCalculator() {}

    public static ManufacturingCosts calculatePerTier(EconomyInputs inputs, boolean includeConfiguredAnchors) {
        Map<Integer, EconomyResult> tiers = new LinkedHashMap<>();
        EconomyResult previous = null;
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            previous = ProductionValuationCalculator.calculateManufacturing(inputs, includeConfiguredAnchors, tier, previous);
            tiers.put(tier, previous);
        }
        return new ManufacturingCosts(tiers);
    }
}
