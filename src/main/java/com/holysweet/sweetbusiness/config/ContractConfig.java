package com.holysweet.sweetbusiness.config;

import com.holysweet.sweetbusiness.contract.generator.ContractGenerationSettings;
import com.holysweet.sweetbusiness.contract.generator.ContractGenerationSettings.TierSettings;
import com.holysweet.sweetbusiness.util.Constants;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.HashMap;
import java.util.Map;

public final class ContractConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue EXTRA_LINE_CHANCE;
    public static final ModConfigSpec.IntValue NON_STACKABLE_RATIO;
    public static final ModConfigSpec.DoubleValue MINIMUM_CAP_PERCENTAGE;
    public static final ModConfigSpec.DoubleValue MAXIMUM_CAP_PERCENTAGE;
    private static final Map<Integer, TierValues> TIERS;

    private ContractConfig() {}

    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("generation");
        EXTRA_LINE_CHANCE = builder.comment("Percentage chance of an extra delivery line, rolled independently once per contract tier.")
                .defineInRange("extraLineChance", Constants.DEFAULT_CONTRACT_EXTRA_LINE_CHANCE, 0.0, 100.0);
        NON_STACKABLE_RATIO = builder.comment("Divide the tier item cap by this ratio for items whose maximum stack size is one. Rounded down, with a minimum of one item.")
                .defineInRange("nonStackableRatio", 8, 1, Integer.MAX_VALUE);
        MINIMUM_CAP_PERCENTAGE = builder.comment("Minimum percentage of the applicable item cap. Each line independently rolls uniformly between the minimum and maximum percentages.",
                        "The resulting cap is rounded down, with a minimum of one item. Minimum must not exceed maximum.")
                .defineInRange("minimumCapPercentage", 50.0, Double.MIN_VALUE, 100.0);
        MAXIMUM_CAP_PERCENTAGE = builder.comment("Maximum percentage of the applicable item cap.")
                .defineInRange("maximumCapPercentage", 100.0, Double.MIN_VALUE, 100.0);
        builder.pop();

        double[] minimums = {1, 11, 51, 251, 751};
        double[] maximums = {10, 50, 250, 750, 3750};
        double[] percentages = {50, 40, 30, 20, 10};
        int[] caps = {64, 320, 3200, 32000, 320000};
        int[] manualCaps = {64, 128, 256, 512, 512};
        Map<Integer, TierValues> tiers = new HashMap<>();
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            int index = tier - Constants.MIN_CONTRACT_TIER;
            builder.push("tier" + tier);
            var minimum = builder.comment("Minimum target reward value, also the minimum final reward value before rounding to currency items.",
                            "Must not exceed maximumRewardValue. Values are economic points, not currency item counts.")
                    .defineInRange("minimumRewardValue", minimums[index], Double.MIN_VALUE, Double.MAX_VALUE);
            var maximum = builder.comment("Maximum target reward value. A uniform reward target is rolled in this range, then divided by the reward percentage to determine the delivery target.")
                    .defineInRange("maximumRewardValue", maximums[index], Double.MIN_VALUE, Double.MAX_VALUE);
            var percentage = builder.comment("Reward value as a percentage of actual delivery value, subject to the minimum reward floor.",
                            "Currency item quantities are rounded up. Delivery values use baseline item values, not manufacturing costs.")
                    .defineInRange("rewardPercentage", percentages[index], Double.MIN_VALUE, 100.0);
            var cap = builder.comment("Maximum stackable industrial (bulk-farmable) items per delivery line before cap variance.",
                            "This is an item count, not a number of stacks.")
                    .defineInRange("maximumItemsPerLine", caps[index], 1, Integer.MAX_VALUE);
            var manualCap = builder.comment("Maximum stackable manual (non-bulk-farmable) items per delivery line before cap variance.",
                            "Non-stackable items are still divided by nonStackableRatio. An item counts as industrial if either its baseline or manufacturing route at the contract's tier is bulk-farmable.")
                    .defineInRange("maximumManualItemsPerLine", manualCaps[index], 1, Integer.MAX_VALUE);
            tiers.put(tier, new TierValues(minimum, maximum, percentage, cap, manualCap));
            builder.pop();
        }
        TIERS = Map.copyOf(tiers);
        SPEC = builder.build();
    }

    public static ContractGenerationSettings capture() {
        Map<Integer, TierSettings> tiers = new HashMap<>();
        TIERS.forEach((tier, config) -> tiers.put(tier, new TierSettings(config.minimum().get(), config.maximum().get(),
                config.percentage().get(), config.cap().get(), config.manualCap().get())));
        return new ContractGenerationSettings(EXTRA_LINE_CHANCE.get(), NON_STACKABLE_RATIO.get(),
                MINIMUM_CAP_PERCENTAGE.get(), MAXIMUM_CAP_PERCENTAGE.get(), tiers);
    }

    private record TierValues(ModConfigSpec.DoubleValue minimum, ModConfigSpec.DoubleValue maximum,
                              ModConfigSpec.DoubleValue percentage, ModConfigSpec.IntValue cap,
                              ModConfigSpec.IntValue manualCap) {}
}
