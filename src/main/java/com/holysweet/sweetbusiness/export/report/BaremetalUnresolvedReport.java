package com.holysweet.sweetbusiness.export.report;

import com.holysweet.sweetbusiness.export.ExportData;
import com.holysweet.sweetbusiness.export.ExportReport;
import com.holysweet.sweetbusiness.valuation.BaselineValuationCalculator;
import com.holysweet.sweetbusiness.valuation.EconomyInputs;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import net.minecraft.server.MinecraftServer;

import java.util.Optional;

public final class BaremetalUnresolvedReport implements ExportReport {

    @Override
    public String name() {
        return "unresolved-baremetal";
    }

    @Override
    public Optional<ExportData> snapshot(MinecraftServer server) {
        return ValuationEngine.getInstance().getCalculationInputs().map(BaremetalUnresolvedReport::compute);
    }

    public static ExportData compute(EconomyInputs inputs) {
        var result = BaselineValuationCalculator.calculate(inputs, false);
        return UnresolvedReport.buildReport(inputs, result);
    }
}
