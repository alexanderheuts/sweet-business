package com.holysweet.sweetbusiness.command;

import com.holysweet.sweetbusiness.valuation.EconomyResult;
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
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;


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
        ProductionTrace.item(context.getSource(), result, item);
        return Command.SINGLE_SUCCESS;
    }

    private static void send(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal(message), false);
    }
}
