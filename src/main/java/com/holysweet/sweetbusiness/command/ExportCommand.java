package com.holysweet.sweetbusiness.command;

import com.holysweet.sweetbusiness.export.ExportHandler;
import com.holysweet.sweetbusiness.export.ExportReport;
import com.holysweet.sweetbusiness.export.report.AnchorReport;
import com.holysweet.sweetbusiness.export.report.BaremetalUnresolvedReport;
import com.holysweet.sweetbusiness.export.report.EconomyBuildReport;
import com.holysweet.sweetbusiness.export.report.FluidReport;
import com.holysweet.sweetbusiness.export.report.RecipeDiscoveryReport;
import com.holysweet.sweetbusiness.export.report.RecipeOutputReport;
import com.holysweet.sweetbusiness.export.report.RecipeAssemblyReport;
import com.holysweet.sweetbusiness.export.report.UnresolvedReport;
import com.holysweet.sweetbusiness.export.report.ValuationReport;
import com.holysweet.sweetbusiness.valuation.build.EconomyBuildManager;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.logging.LogUtils;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import org.slf4j.Logger;

import java.io.IOException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ExportCommand {

    private static final Logger LOGGER = LogUtils.getLogger();

    private ExportCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return register(List.of(new AnchorReport(), new ValuationReport(), new UnresolvedReport(),
                new BaremetalUnresolvedReport(), new FluidReport(), new RecipeDiscoveryReport(), new RecipeOutputReport(),
                new RecipeAssemblyReport(), new EconomyBuildReport()));
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(List<ExportReport> reports) {
        List<ExportReport> ordered = reports.stream().sorted(Comparator.comparing(ExportReport::name)).toList();
        var command = Commands.literal("export")
                .requires(source -> source.hasPermission(2))
                .executes(context -> {
                    String message = ordered.isEmpty() ? "No export reports are registered."
                            : "Available reports: " + String.join(", ", ordered.stream().map(ExportReport::name).toList());
                    context.getSource().sendSuccess(() -> Component.literal(message), false);
                    return Command.SINGLE_SUCCESS;
                });
        Set<String> names = new HashSet<>();
        for (ExportReport report : ordered) {
            ExportReport.validateName(report.name());
            if (!names.add(report.name())) {
                throw new IllegalArgumentException("Duplicate export report name: " + report.name());
            }
            command.then(Commands.literal(report.name()).executes(context -> execute(context.getSource(), report)));
        }
        return command;
    }

    private static int execute(CommandSourceStack source, ExportReport report) {
        if (report instanceof BaremetalUnresolvedReport) {
            return executeBaremetalAsync(source, report.name());
        }
        try {
            var result = ExportHandler.export(report, source.getServer());
            if (result.isEmpty()) {
                source.sendFailure(Component.literal("Export data unavailable for " + report.name() + "."));
                return 0;
            }
            sendSuccess(source, result.get());
            return Command.SINGLE_SUCCESS;
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Could not export report {}", report.name(), exception);
            source.sendFailure(Component.literal("Could not export " + report.name() + "; see server log for details."));
            return 0;
        }
    }

    private static int executeBaremetalAsync(CommandSourceStack source, String reportName) {
        var economy = CommandSupport.requireEconomy(source);
        if (economy.isEmpty()) return 0;
        var inputs = economy.get().inputs();
        var server = source.getServer();
        boolean queued = EconomyBuildManager.getInstance().submitDiagnostic(server, () -> {
            try {
                var data = BaremetalUnresolvedReport.compute(inputs);
                var result = ExportHandler.write(reportName, data);
                server.execute(() -> sendSuccess(source, result));
            } catch (IOException | RuntimeException exception) {
                LOGGER.error("Could not export report {}", reportName, exception);
                server.execute(() -> source.sendFailure(
                        Component.literal("Could not export " + reportName + "; see server log for details.")));
            }
        });
        if (!queued) {
            source.sendFailure(Component.literal("Background worker is unavailable for " + reportName + "."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Exporting " + reportName + " in the background..."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static void sendSuccess(CommandSourceStack source, ExportHandler.ExportResult result) {
        String path = result.path().toString();
        Component link = Component.literal(path).withStyle(style -> style
                .withColor(ChatFormatting.AQUA)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, path))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.literal("Click to copy export path"))));
        source.sendSuccess(() -> Component.literal("Exported " + result.rowCount() + " rows to ")
                .append(link), false);
    }
}
