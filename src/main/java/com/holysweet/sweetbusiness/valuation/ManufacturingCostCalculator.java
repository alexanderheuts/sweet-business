package com.holysweet.sweetbusiness.valuation;

import org.jetbrains.annotations.Nullable;

public final class ManufacturingCostCalculator {

    private ManufacturingCostCalculator() {}

    public static EconomyResult calculateTier(EconomyInputs inputs, boolean includeConfiguredAnchors,
                                               int tier, @Nullable EconomyResult inherited) {
        return ProductionValuationCalculator.calculateManufacturing(inputs, includeConfiguredAnchors, tier, inherited);
    }
}
