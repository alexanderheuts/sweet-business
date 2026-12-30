package com.holysweet.sweetbusiness.command;

import com.holysweet.sweetbusiness.valuation.EconomyResult.SourceStep;
import com.holysweet.sweetbusiness.valuation.EconomyResult;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;

final class ProductionTrace {

    private ProductionTrace() {}

    static void item(CommandSourceStack source, EconomyResult result, Item item) {
        print(source, result, BuiltInRegistries.ITEM.getKey(item).toString(), false, result.getValuation(item),
                result.sourceSteps().get(item), "", Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    static void fluid(CommandSourceStack source, EconomyResult result, Fluid fluid) {
        var entry = result.fluidValues().get(fluid);
        print(source, result, BuiltInRegistries.FLUID.getKey(fluid).toString(), true,
                entry == null ? ItemValuation.UNKNOWN : entry.valuation(), entry == null ? null : entry.step(),
                "", Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private static void print(CommandSourceStack source, EconomyResult result, String id, boolean fluid,
                               ItemValuation value, SourceStep step, String indent, Set<SourceStep> expanded) {
        if (!value.isKnown()) {
            send(source, indent + id + " | UNKNOWN");
            return;
        }
        send(source, String.format(Locale.ROOT, "%s%s | Value%s: %.8f | Depth: %d | Tier: %d",
                indent, id, fluid ? " per 1 B" : "", value.value(), value.depth(), value.techLevel()));
        if (step == null) {
            send(source, indent + "  Source step unavailable.");
            return;
        }
        if (!expanded.add(step)) {
            send(source, indent + "  (path already shown)");
            return;
        }
        send(source, indent + "  Source: " + step.source() + " | " + step.detail());
        if (step.processing() != null) {
            var processing = step.processing();
            var properties = processing.properties();
            send(source, String.format(Locale.ROOT, "%s  Route: %s | Heat: %s | Processing tier: %d | %s",
                    indent, processing.route().id(), processing.route().heat().name().toLowerCase(Locale.ROOT),
                    properties.techTier(), properties.isManual() ? "manual" : "industrial"));
            send(source, indent + "  Processing source: " + properties.source() + " | " + properties.matchedRule());
        }
        if (step.assembly() != null) {
            var assembly = step.assembly();
            send(source, indent + "  Assembly: " + assembly.loops() + " loops x " + assembly.stepsPerLoop() + " steps");
            for (var operation : assembly.operations()) {
                var properties = operation.processing().properties();
                CommandSupport.sendFormatted(source,
                        "%s    Loop %d, step %d: %s | Tier: %d | %s | Heat: %s | +%.2f%% | %.8f -> %.8f",
                        indent, operation.loop(), operation.step(), operation.recipeType(), properties.techTier(),
                        properties.isManual() ? "manual" : "industrial",
                        operation.processing().route().heat().name().toLowerCase(Locale.ROOT),
                        operation.markupPercentage(), operation.costBeforeMarkup(), operation.costAfterMarkup());
                for (var ingredient : operation.ingredients()) send(source, String.format(Locale.ROOT,
                        "%s      Added: %dx %s | Net cost: %.8f%s", indent, ingredient.amount(),
                        BuiltInRegistries.ITEM.getKey(ingredient.item()), ingredient.cost(),
                        ingredient.item() == ingredient.remainder() ? " (reusable)" : ""));
                for (var ingredient : operation.fluids()) send(source, String.format(Locale.ROOT,
                        "%s      Added: %d mB %s | Cost: %.8f", indent, ingredient.amount(),
                        BuiltInRegistries.FLUID.getKey(ingredient.fluid()), ingredient.cost()));
            }
        }
        if (value.isConfigOverride()) send(source, String.format(Locale.ROOT,
                "%s  Hard config anchor | Diagnostic cost: %.8f", indent, value.calculatedCost()));
        if (step.ingredients().isEmpty() && step.fluids().isEmpty()) return;
        send(source, String.format(Locale.ROOT, "%s  Expected yield: %.5f%s | Processing markup: %.2f%%",
                indent, step.outputCount(), fluid ? " mB" : " items", step.markupPercentage()));
        if (step.assembly() != null) send(source, indent + "  Markup above is effective across the full assembly.");
        if (step.outputShares() > 1) send(source, indent + "  Input budget share: 1/" + step.outputShares()
                + " (distinct item/fluid outputs)");
        double inputCost = step.ingredients().stream().mapToDouble(EconomyResult.IngredientUse::cost).sum()
                + step.fluids().stream().mapToDouble(EconomyResult.FluidUse::cost).sum();
        send(source, String.format(Locale.ROOT, "%s  Input cost after remainder credits: %.8f", indent, inputCost));
        for (var ingredient : step.ingredients()) {
            send(source, indent + "  " + ingredient.amount() + "x ingredient:");
            if (ingredient.remainder() != null) send(source, indent + "  Returned per item: "
                    + BuiltInRegistries.ITEM.getKey(ingredient.remainder()));
            var path = ingredient.path();
            print(source, result, BuiltInRegistries.ITEM.getKey(ingredient.item()).toString(), false,
                    path == null ? result.getValuation(ingredient.item()) : path.valuation(),
                    path == null ? result.sourceSteps().get(ingredient.item()) : path.step(), indent + "    ", expanded);
        }
        for (var ingredient : step.fluids()) {
            send(source, String.format(Locale.ROOT, "%s  %d mB fluid | Contribution: %.8f",
                    indent, ingredient.amount(), ingredient.cost()));
            var path = ingredient.path();
            var entry = result.fluidValues().get(ingredient.fluid());
            print(source, result, BuiltInRegistries.FLUID.getKey(ingredient.fluid()).toString(), true,
                    path != null ? path.valuation() : entry == null ? ItemValuation.UNKNOWN : entry.valuation(),
                    path != null ? path.step() : entry == null ? null : entry.step(), indent + "    ", expanded);
        }
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
