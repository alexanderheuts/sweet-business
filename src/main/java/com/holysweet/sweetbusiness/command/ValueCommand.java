package com.holysweet.sweetbusiness.command;

import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.EconomyResult;
import com.holysweet.sweetbusiness.util.Constants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.NotNull;
import java.util.Locale;

public class ValueCommand {

    public static ArgumentBuilder<CommandSourceStack, ?> register(CommandBuildContext buildContext) {
        return Commands.literal("value")
                .then(FluidCommand.register(false))
                .then(Commands.argument("item", ItemArgument.item(buildContext))
                        .executes(ValueCommand::execute)
                        .then(Commands.literal("manufacturing")
                                .then(Commands.argument("tier", IntegerArgumentType.integer(
                                                Constants.MIN_CONTRACT_TIER, Constants.MAX_CONTRACT_TIER))
                                        .executes(ValueCommand::executeManufacturing)))
                );
    }

    private static int execute(CommandContext<CommandSourceStack> context) {
        // Extract the item from the player's argument
        ItemInput itemInput = ItemArgument.getItem(context, "item");
        Item item = itemInput.getItem();
        String itemName = BuiltInRegistries.ITEM.getKey(item).toString();

        var snapshot = ValuationEngine.getInstance().getEconomy();
        if (snapshot.isEmpty()) {
            context.getSource().sendFailure(Component.literal("Economy data is unavailable."));
            return 0;
        }
        ItemValuation valuation = snapshot.get().baseline().getValuation(item);

        if (valuation == ItemValuation.UNKNOWN) {
            context.getSource().sendFailure(Component.literal("§cNo valuation data found for: " + itemName));
            return 0;
        }

        // Determine the item's origin based on depth and override flags
        String output = evaluateAndBuildValue(valuation, itemName);
        context.getSource().sendSuccess(() -> Component.literal(output), false);
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            printManufacturing(context.getSource(), snapshot.get().manufacturing().atTier(tier), item, tier);
        }

        return Command.SINGLE_SUCCESS;
    }

    private static int executeManufacturing(CommandContext<CommandSourceStack> context) {
        var snapshot = ValuationEngine.getInstance().getEconomy();
        if (snapshot.isEmpty()) {
            context.getSource().sendFailure(Component.literal("Economy data is unavailable."));
            return 0;
        }
        Item item = ItemArgument.getItem(context, "item").getItem();
        int tier = IntegerArgumentType.getInteger(context, "tier");
        printManufacturing(context.getSource(), snapshot.get().manufacturing().atTier(tier), item, tier);
        return Command.SINGLE_SUCCESS;
    }

    private static void printManufacturing(CommandSourceStack source, EconomyResult result, Item item, int tier) {
        ItemValuation cost = result.getValuation(item);
        var step = result.sourceSteps().get(item);
        String message = cost.isKnown()
                ? String.format(Locale.ROOT, "T%d manufacturing cost: %.5f | Depth: %d | Route tier: %d | Source: %s",
                        tier, cost.value(), cost.depth(), cost.techLevel(), step == null ? "unknown" : step.detail())
                : "T" + tier + " manufacturing cost: unavailable";
        source.sendSuccess(() -> Component.literal(message), false);
    }

    private static @NotNull String evaluateAndBuildValue(ItemValuation valuation, String itemName) {
        String origin;
        if (valuation.isConfigOverride()) {
            origin = "§6[Config Override]";
        } else if (valuation.depth() == 0) {
            origin = "§a[Base Resource]";
        } else {
            origin = "§b[Crafted - Depth " + valuation.depth() + "]";
        }

        // Format the output message
        return String.format(Locale.ROOT, "§fBaseline value of §e%s§f: §a%.5f §7(Calculated cost: %.5f) §r%s",
                itemName,
                valuation.value(),
                valuation.calculatedCost(),
                origin);
    }
}
