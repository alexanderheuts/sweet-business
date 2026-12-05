package com.holysweet.sweetbusiness.valuation.fluid;

import com.holysweet.sweetbusiness.discovery.fluid.FluidDiscoverer.DiscoveryResult;
import com.holysweet.sweetbusiness.valuation.EconomyInputs.ConfiguredAnchor;
import com.holysweet.sweetbusiness.valuation.recipe.ProcessingTax;
import net.minecraft.world.level.material.Fluid;

import java.util.Map;

public record FluidInputs(DiscoveryResult discovery, Map<Fluid, ConfiguredAnchor> overrides,
                          double renewableBaseline, double nonRenewableBaseline,
                          int fillingTier, boolean manualFilling, ProcessingTax fillingTax) {
    public FluidInputs {
        overrides = Map.copyOf(overrides);
    }
}
