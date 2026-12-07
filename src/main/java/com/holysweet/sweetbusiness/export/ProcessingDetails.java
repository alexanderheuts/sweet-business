package com.holysweet.sweetbusiness.export;

import com.holysweet.sweetbusiness.valuation.EconomyResult.SourceStep;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class ProcessingDetails {

    private ProcessingDetails() {}

    public static List<String> columns(String prefix) {
        return List.of(prefix + "processing_route", prefix + "heat", prefix + "processing_tier",
                prefix + "processing_type", prefix + "processing_source", prefix + "processing_rule",
                prefix + "assembly_loops", prefix + "assembly_steps_per_loop");
    }

    public static List<?> cells(@Nullable SourceStep step) {
        if (step == null || step.processing() == null) return List.of("", "", "", "", "", "", "", "");
        var processing = step.processing();
        var properties = processing.properties();
        return List.of(processing.route().id().toString(), processing.route().heat().name(), properties.techTier(),
                properties.isManual() ? "manual" : "industrial", properties.source().name(), properties.matchedRule(),
                step.assembly() == null ? "" : step.assembly().loops(),
                step.assembly() == null ? "" : step.assembly().stepsPerLoop());
    }
}
