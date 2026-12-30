package com.holysweet.sweetbusiness.util;

public final class Constants {

    public static final int BASE_MOB_TIER = 1;
    public static final int MAX_MOB_TIER = 5;
    public static final double MOB_HIGH_HEALTH_THRESHOLD = 80.0;
    public static final double MOB_MODERATE_HEALTH_THRESHOLD = 40.0;
    public static final int MOB_XP_SIMULATION_ITERATIONS = 50;
    public static final int MOB_LOOT_SIMULATION_ITERATIONS = 100;
    public static final int CROP_LOOT_SIMULATION_ITERATIONS = 100;
    public static final int BLOCK_LOOT_SIMULATION_ITERATIONS = 100;
    public static final int GRASS_LOOT_SIMULATION_ITERATIONS = 100;
    public static final int TREE_LOOT_SIMULATION_ITERATIONS = 100;
    public static final double DEFAULT_CROP_BASELINE = 0.01;
    public static final double DEFAULT_SAPLING_BASELINE = 0.01;
    public static final double DEFAULT_TREE_WOOD_BASELINE = 0.016;
    public static final double DEFAULT_MOB_XP_VALUE_MULTIPLIER = 1.0;

    // Contract details
    public static final int MIN_CONTRACT_TIER = 1;
    public static final int MAX_CONTRACT_TIER = 5;
    public static final int BASE_CONTRACT_LINES = 1;
    public static final double CONTRACT_MIN_LINE_WEIGHT = 0.1;
    public static final double CONTRACT_MAX_LINE_WEIGHT = 0.9;
    public static final double DEFAULT_CONTRACT_EXTRA_LINE_CHANCE = 15.0;
    public static final int CONTRACT_MAX_GENERATION_ATTEMPTS = 5;
    public static final double CONTRACT_MIN_REWARD_MARGIN = 0.90;
    public static final int CONTRACT_OFFERS_PER_TIER = 3;
    public static final int DAILY_CONTRACT_OFFER_COUNT =
            (MAX_CONTRACT_TIER - MIN_CONTRACT_TIER + 1) * CONTRACT_OFFERS_PER_TIER;
    public static final long TICKS_PER_MINECRAFT_DAY = 24000L;
    public static final int CONTRACT_PRINT_TICKS = 60;

    // Valuation Engine Defaults
    public static final int ENGINE_MAX_ITERATIONS = 25;

    // Comparison tolerance only; smaller positive item values remain usable.
    public static final double VALUE_EPSILON = 0.00001;
    public static final double DEFAULT_RENEWABLE_FLUID_BASELINE = 0.002;
    public static final double DEFAULT_NON_RENEWABLE_FLUID_BASELINE = 0.02;

    // Default fallback values for un-calculatable states
    public static final double UNKNOWN_VALUE = -1.0;
    public static final int UNKNOWN_DEPTH = -1;
    public static final int UNKNOWN_TECH_LEVEL = -1;

    // Base defaults for standard crafting
    public static final int BASE_TECH_LEVEL = 1;

    private Constants() {
    }
}
