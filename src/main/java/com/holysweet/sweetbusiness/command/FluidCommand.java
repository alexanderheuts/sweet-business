package com.holysweet.sweetbusiness.command;

import com.holysweet.sweetbusiness.discovery.fluid.FluidDiscoverer;
import com.holysweet.sweetbusiness.evaluation.fluid.FluidEvaluator;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.EconomyResult;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;

import java.util.Locale;

public final class FluidCommand {

    private FluidCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> register(boolean trace) {
        return Commands.literal("fluid")
                .then(Commands.argument("fluid", ResourceLocationArgument.id())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                                BuiltInRegistries.FLUID.keySet(), builder))
                        .executes(context -> execute(context, trace, 0))
                        .then(Commands.literal("manufacturing")
                                .then(Commands.argument("tier", IntegerArgumentType.integer(
                                                Constants.MIN_CONTRACT_TIER, Constants.MAX_CONTRACT_TIER))
                                        .executes(context -> execute(context, trace,
                                                IntegerArgumentType.getInteger(context, "tier"))))));
    }

    private static int execute(CommandContext<CommandSourceStack> context, boolean trace, int tier) {
        var snapshot = ValuationEngine.getInstance().getEconomy();
        if (snapshot.isEmpty()) {
            context.getSource().sendFailure(Component.literal("Economy data is unavailable."));
            return 0;
        }
        var id = ResourceLocationArgument.getId(context, "fluid");
        if (!BuiltInRegistries.FLUID.containsKey(id)) {
            context.getSource().sendFailure(Component.literal("Unknown fluid: " + id));
            return 0;
        }
        Fluid fluid = FluidDiscoverer.sourceFluid(BuiltInRegistries.FLUID.get(id));
        var economy = snapshot.get();
        EconomyResult result = tier == 0 ? economy.baseline() : economy.manufacturing().atTier(tier);
        if (trace) ProductionTrace.fluid(context.getSource(), result, fluid);
        else printValue(context.getSource(), result, fluid, tier == 0 ? "Baseline" : "T" + tier + " manufacturing");
        var properties = economy.inputs().fluids().discovery().fluids().get(fluid);
        if (properties != null) {
            String renewal = properties.sources().isEmpty() ? "unknown (no natural source)"
                    : FluidEvaluator.sourceRenewal(properties).name();
            send(context.getSource(), "Supports source renewal: " + renewal);
            if (trace) {
                properties.sources().stream().sorted(java.util.Comparator.comparing(Object::toString)).forEach(source ->
                        send(context.getSource(), "  " + source.dimension() + " | " + source.detail()
                                + " | Source renewal: " + (source.supportsSourceRenewal() == null ? "UNKNOWN" : source.supportsSourceRenewal())));
            }
        }
        if (!trace && tier == 0) {
            for (int current = Constants.MIN_CONTRACT_TIER; current <= Constants.MAX_CONTRACT_TIER; current++) {
                printValue(context.getSource(), economy.manufacturing().atTier(current), fluid, "T" + current + " manufacturing");
            }
        }
        return Command.SINGLE_SUCCESS;
    }

    private static void printValue(CommandSourceStack source, EconomyResult result, Fluid fluid, String label) {
        var entry = result.fluidValues().get(fluid);
        String id = BuiltInRegistries.FLUID.getKey(fluid).toString();
        if (entry == null) {
            send(source, label + " | " + id + " | UNKNOWN");
            return;
        }
        var value = entry.valuation();
        send(source, String.format(Locale.ROOT,
                "%s | %s | Value per 1 B: %.8f | Calculated: %.8f | Depth: %d | Tier: %d | Source: %s | %s",
                label, id, value.value(), value.calculatedCost(), value.depth(), value.techLevel(),
                entry.source().type(), entry.source().detail()));
    }

    private static void send(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), false);
    }
}
