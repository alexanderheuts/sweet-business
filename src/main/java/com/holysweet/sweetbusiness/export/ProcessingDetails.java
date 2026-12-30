package com.holysweet.sweetbusiness.export;

import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.EconomyResult.SourceStep;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class ProcessingDetails {

    private ProcessingDetails() {}

    public static List<String> columns(String prefix) {
        return List.of(prefix + "processing_route", prefix + "heat", prefix + "processing_tier",
                prefix + "processing_type", prefix + "processing_source", prefix + "processing_rule",
                prefix + "assembly_loops", prefix + "assembly_steps_per_loop");
    }

    public static List<String> manufacturingColumns(String valueColumn, String calculatedColumn) {
        List<String> result = new ArrayList<>();
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            String prefix = "manufacturing_t" + tier + "_";
            result.addAll(List.of(prefix + valueColumn, prefix + calculatedColumn, prefix + "depth",
                    prefix + "route_tier", prefix + "source", prefix + "source_detail"));
            result.addAll(columns(prefix));
        }
        return result;
    }

    public static List<?> manufacturingCells(@Nullable ItemValuation value, @Nullable String sourceType,
                                             @Nullable String sourceDetail, @Nullable SourceStep step) {
        boolean known = value != null && value.isKnown();
        List<Object> row = new ArrayList<>(List.of(
                known ? value.value() : "", known ? value.calculatedCost() : "",
                known ? value.depth() : "", known ? value.techLevel() : "",
                sourceType == null ? "" : sourceType, sourceDetail == null ? "" : sourceDetail));
        row.addAll(cells(step));
        return row;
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
