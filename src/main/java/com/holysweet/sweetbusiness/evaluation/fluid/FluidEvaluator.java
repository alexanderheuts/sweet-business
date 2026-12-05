package com.holysweet.sweetbusiness.evaluation.fluid;

import com.holysweet.sweetbusiness.discovery.fluid.FluidDiscoverer.FluidProperties;

public final class FluidEvaluator {

    private FluidEvaluator() {}

    public enum SourceRenewal { SUPPORTED, UNSUPPORTED, UNKNOWN }

    public static SourceRenewal sourceRenewal(FluidProperties fluid) {
        if (fluid.sources().stream().anyMatch(source -> Boolean.TRUE.equals(source.supportsSourceRenewal()))) {
            return SourceRenewal.SUPPORTED;
        }
        if (fluid.sources().isEmpty() || fluid.sources().stream().anyMatch(source -> source.supportsSourceRenewal() == null)) {
            return SourceRenewal.UNKNOWN;
        }
        return SourceRenewal.UNSUPPORTED;
    }
}
