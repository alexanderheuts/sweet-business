package com.holysweet.sweetbusiness.command;

import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import com.holysweet.sweetbusiness.valuation.build.EconomyBuildManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Optional;

final class CommandSupport {

    private CommandSupport() {}

    static Optional<ValuationEngine.Economy> requireEconomy(CommandSourceStack source) {
        var economy = ValuationEngine.getInstance().getEconomy();
        if (economy.isEmpty()) {
            String key = EconomyBuildManager.getInstance().isBuilding(source.getServer())
                    ? "message.sweetbusiness.economy.building" : "message.sweetbusiness.economy.unavailable";
            source.sendFailure(Component.translatable(key));
        }
        return economy;
    }

    static void send(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), false);
    }

    static void sendFormatted(CommandSourceStack source, String format, Object... arguments) {
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT, format, arguments)), false);
    }
}
