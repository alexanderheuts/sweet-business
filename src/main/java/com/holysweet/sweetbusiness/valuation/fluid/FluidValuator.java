package com.holysweet.sweetbusiness.valuation.fluid;

import com.holysweet.sweetbusiness.evaluation.fluid.FluidEvaluator;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AnchorSource;
import com.holysweet.sweetbusiness.valuation.EconomyResult.SourceStep;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidType;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

public final class FluidValuator {

    private FluidValuator() {}

    public record FluidValue(ItemValuation valuation, AnchorSource source, SourceStep step) {
        public FluidValue(ItemValuation valuation, AnchorSource source) {
            this(valuation, source, new SourceStep(source.type(), source.detail(), FluidType.BUCKET_VOLUME, 0, java.util.List.of()));
        }
    }

    public static Map<Fluid, FluidValue> calculate(FluidInputs inputs, boolean includeOverrides, int maximumTier) {
        Map<Fluid, FluidValue> values = new HashMap<>();
        inputs.discovery().fluids().forEach((fluid, properties) -> {
            if (properties.sources().isEmpty()) return;
            var renewal = FluidEvaluator.sourceRenewal(properties);
            if (renewal == FluidEvaluator.SourceRenewal.UNKNOWN) return;
            boolean renewable = renewal == FluidEvaluator.SourceRenewal.SUPPORTED;
            double price = renewable ? inputs.renewableBaseline() : inputs.nonRenewableBaseline();
            String detail = properties.sources().stream().map(source -> source.dimension() + ":" + source.detail())
                    .sorted().distinct().collect(Collectors.joining(";"));
            values.put(fluid, new FluidValue(new ItemValuation(price, 0, Constants.BASE_TECH_LEVEL, renewable),
                    new AnchorSource("worldgen_fluid", detail)));
        });
        if (includeOverrides) inputs.overrides().forEach((fluid, anchor) -> {
            FluidValue natural = values.remove(fluid);
            if (anchor.value().techLevel() > maximumTier) return;
            ItemValuation value = anchor.value();
            if (natural != null) value = value.withCalculatedCost(natural.valuation().value())
                    .withBulkFarmable(natural.valuation().isBulkFarmable());
            values.put(fluid, new FluidValue(value, anchor.source()));
        });
        return Map.copyOf(values);
    }
}
