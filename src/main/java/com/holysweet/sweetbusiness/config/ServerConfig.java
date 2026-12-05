package com.holysweet.sweetbusiness.config;

import com.holysweet.sweetbusiness.util.Constants;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public final class ServerConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue CONTRACT_EXTRA_LINE_CHANCE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> CONTRACT_ITEM_BLACKLIST;
    public static final ModConfigSpec.DoubleValue CONTRACT_DROP_CHANCE;
    public static final ModConfigSpec.BooleanValue SPAWN_EGGS_ENABLE_FARMING;

    private ServerConfig() {}

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("contract_generation");
        CONTRACT_EXTRA_LINE_CHANCE = builder
                .comment("Percentage chance of an extra delivery line, rolled independently once per contract tier.")
                .defineInRange("extraLineChance", Constants.DEFAULT_CONTRACT_EXTRA_LINE_CHANCE, 0.0, 100.0);
        CONTRACT_ITEM_BLACKLIST = builder
                .comment("Item IDs that cannot be requested in newly generated contracts.",
                        "Applies to terminal offers, mob drops, and command-generated contracts.",
                        "Does not remove valuations or change existing offers and printed contracts.")
                .defineListAllowEmpty("itemBlacklist", List.of(
                                "sweetbusiness:contract",
                                "sweetbusiness:contract_terminal_1",
                                "sweetbusiness:contract_terminal_2",
                                "sweetbusiness:contract_terminal_3",
                                "sweetbusiness:contract_terminal_4",
                                "sweetbusiness:contract_terminal_5",
                                "sweetbusiness:shipping_crate"),
                        () -> "minecraft:diamond", ServerConfig::validateItemId);
        builder.pop();

        builder.push("mob_loot");
        CONTRACT_DROP_CHANCE = builder
                .comment("Percentage chance for an Enemy killed by a player to drop a contract.",
                        "Requires eligible items in the killing player's CraftableSet. Looting has no effect.")
                .defineInRange("contractDropChance", 1.0, 0.0, 100.0);
        SPAWN_EGGS_ENABLE_FARMING = builder
                .comment("Assume mobs with registered spawn eggs can be farmed industrially.",
                        "Disable if the modpack cannot use spawn eggs to configure mob spawners.")
                .define("spawnEggsEnableFarming", true);
        builder.pop();

        SPEC = builder.build();
    }

    private static boolean validateItemId(Object value) {
        if (!(value instanceof String id)) return false;
        int separator = id.indexOf(':');
        return separator > 0 && separator < id.length() - 1 && ResourceLocation.tryParse(id) != null;
    }
}
