package com.holysweet.sweetbusiness.command;

import com.holysweet.sweetbusiness.valuation.EconomyResult;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import com.holysweet.sweetbusiness.util.Constants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class TraceCommand {

    public static ArgumentBuilder<CommandSourceStack, ?> register(CommandBuildContext buildContext) {
        return Commands.literal("trace")
                .then(FluidCommand.register(true))
                .then(Commands.argument("item", ItemArgument.item(buildContext))
                        .executes(context -> execute(context, false, Constants.MAX_CONTRACT_TIER))
                        .then(Commands.literal("manufacturing")
                                .executes(context -> execute(context, true, Constants.MAX_CONTRACT_TIER))
                                .then(Commands.argument("tier", IntegerArgumentType.integer(
                                                Constants.MIN_CONTRACT_TIER, Constants.MAX_CONTRACT_TIER))
                                        .executes(context -> execute(context, true,
                                                IntegerArgumentType.getInteger(context, "tier"))))));
    }

    private static int execute(CommandContext<CommandSourceStack> context, boolean manufacturing, int tier) {
        var snapshot = ValuationEngine.getInstance().getEconomy();
        if (snapshot.isEmpty()) {
            context.getSource().sendFailure(Component.literal("Economy data is unavailable."));
            return 0;
        }
        Item item = ItemArgument.getItem(context, "item").getItem();
        EconomyResult result = manufacturing ? snapshot.get().manufacturing().atTier(tier) : snapshot.get().baseline();
        send(context, manufacturing ? "Manufacturing cost trace | Tier ceiling: " + tier : "Shortest-path baseline trace");
        printStep(context, result, item, result.getValuation(item), result.sourceSteps().get(item), "",
                Collections.newSetFromMap(new IdentityHashMap<>()));
        return Command.SINGLE_SUCCESS;
    }

    private static void printStep(CommandContext<CommandSourceStack> context, EconomyResult result,
                                  Item item, ItemValuation value,
                                  EconomyResult.SourceStep step, String indent, Set<EconomyResult.SourceStep> expanded) {
        String itemId = BuiltInRegistries.ITEM.getKey(item).toString();
        if (!value.isKnown()) {
            send(context, indent + itemId + " | UNKNOWN");
            return;
        }
        send(context, String.format(Locale.ROOT, "%s%s | Value: %.5f | Depth: %d | Tier: %d",
                indent, itemId, value.value(), value.depth(), value.techLevel()));
        if (step == null) {
            send(context, indent + "  Source step unavailable.");
            return;
        }
        if (!expanded.add(step)) {
            send(context, indent + "  (path already shown)");
            return;
        }
        send(context, indent + "  Source: " + step.source() + " | " + step.detail());
        if (value.isConfigOverride()) {
            send(context, String.format(Locale.ROOT, "%s  Hard config anchor | Diagnostic cost: %.5f",
                    indent, value.calculatedCost()));
        }
        if (step.ingredients().isEmpty() && step.fluids().isEmpty()) return;
        send(context, String.format(Locale.ROOT, "%s  Yield: %d | Processing markup: %.2f%%",
                indent, step.outputCount(), step.markupPercentage()));
        Map<Item, Integer> counts = new LinkedHashMap<>();
        Map<Item, EconomyResult.IngredientUse> ingredients = new LinkedHashMap<>();
        for (var ingredient : step.ingredients()) {
            counts.merge(ingredient.item(), 1, Integer::sum);
            ingredients.putIfAbsent(ingredient.item(), ingredient);
        }
        double inputCost = step.ingredients().stream().mapToDouble(EconomyResult.IngredientUse::cost).sum()
                + step.fluids().stream().mapToDouble(EconomyResult.FluidUse::cost).sum();
        send(context, String.format(Locale.ROOT, "%s  Input cost after remainder credits: %.5f", indent, inputCost));
        step.ingredients().stream().filter(ingredient -> ingredient.remainder() != null).forEach(ingredient ->
                send(context, indent + "  Returned item: " + BuiltInRegistries.ITEM.getKey(ingredient.remainder())));
        counts.forEach((itemKey, count) -> {
            send(context, indent + "  " + count + "x ingredient:");
            var ingredient = ingredients.get(itemKey);
            var path = ingredient.path();
            printStep(context, result, itemKey, path == null ? result.getValuation(itemKey) : path.valuation(),
                    path == null ? result.sourceSteps().get(itemKey) : path.step(), indent + "    ", expanded);
        });
        for (var fluid : step.fluids()) {
            send(context, String.format(Locale.ROOT, "%s  %d mB fluid | Contribution: %.5f",
                    indent, fluid.amount(), fluid.cost()));
            FluidCommand.printValue(context.getSource(), result, fluid.fluid(), "Fluid anchor", indent + "    ");
        }
    }

    private static void send(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal(message), false);
    }
}
