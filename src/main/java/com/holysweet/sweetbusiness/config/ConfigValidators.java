package com.holysweet.sweetbusiness.config;

import com.holysweet.sweetbusiness.util.Constants;
import net.minecraft.resources.ResourceLocation;

final class ConfigValidators {

    private ConfigValidators() {}

    static boolean isResourceId(Object value) {
        if (!(value instanceof String id)) return false;
        int separator = id.indexOf(':');
        return separator > 0 && separator < id.length() - 1 && ResourceLocation.tryParse(id) != null;
    }

    static boolean isProcessingType(Object value) {
        return "manual".equals(value) || "industrial".equals(value);
    }

    static boolean isTier(int tier) {
        return tier >= Constants.MIN_CONTRACT_TIER && tier <= Constants.MAX_CONTRACT_TIER;
    }

    static boolean isAnchor(Object value) {
        if (!(value instanceof String entry)) return false;
        String[] parts = entry.split("=", -1);
        if (parts.length != 2 || !isResourceId(parts[0])) return false;
        String[] settings = parts[1].split(";", -1);
        if (settings.length < 1 || settings.length > 2) return false;
        try {
            double price = Double.parseDouble(settings[0]);
            int tier = settings.length == 2 ? Integer.parseInt(settings[1]) : Constants.BASE_TECH_LEVEL;
            return Double.isFinite(price) && price > 0 && isTier(tier);
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    static boolean isProcessingRule(Object value, int tierIndex) {
        if (!(value instanceof String entry)) return false;
        String[] parts = entry.split(":", -1);
        if (parts.length != tierIndex + 2 || !isProcessingType(parts[tierIndex + 1])) return false;
        if (!parts[0].matches("[a-z0-9_.-]+")) return false;
        if (tierIndex == 2 && (parts[1].isEmpty() || ResourceLocation.tryParse(parts[0] + ":" + parts[1]) == null)) {
            return false;
        }
        try {
            return isTier(Integer.parseInt(parts[tierIndex]));
        } catch (NumberFormatException exception) {
            return false;
        }
    }
}
