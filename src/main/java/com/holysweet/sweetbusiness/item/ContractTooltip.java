package com.holysweet.sweetbusiness.item;

import com.holysweet.sweetbusiness.contract.Contract;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ContractTooltip {

    private static final int MAX_REQUEST_SUMMARY_CHARS = 60;
    private static final String REQUESTS_PREFIX = "Requests: ";

    private ContractTooltip() {}

    public static String formatQuantity(int quantity) {
        return String.format(Locale.ROOT, "%,d", quantity).replace(',', '.');
    }

    public static List<Component> details(Contract contract) {
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.translatable("tooltip.sweetbusiness.contract.tier", contract.tier())
                .withStyle(ChatFormatting.GRAY));
        String summary = buildRequestSummary(contract);
        tooltip.add(Component.translatable("tooltip.sweetbusiness.contract.requests", summary)
                .withStyle(ChatFormatting.GRAY));
        Component reward = Component.translatable("tooltip.sweetbusiness.contract.reward",
                formatQuantity(contract.reward().quantity()), itemName(contract.reward().itemId()));
        tooltip.add(reward.copy().withStyle(ChatFormatting.GOLD));
        return List.copyOf(tooltip);
    }

    private static String buildRequestSummary(Contract contract) {
        var lines = contract.lines();
        if (lines.isEmpty()) return "";
        StringBuilder builder = new StringBuilder(itemName(lines.getFirst().itemId()).getString());
        int shown = 1;
        for (int i = 1; i < lines.size(); i++) {
            String next = itemName(lines.get(i).itemId()).getString();
            int remainingAfter = lines.size() - (i + 1);
            String suffix = remainingAfter > 0 ? ", +" + remainingAfter + " more" : "";
            int candidateLength = REQUESTS_PREFIX.length() + builder.length() + 2 + next.length() + suffix.length();
            if (candidateLength > MAX_REQUEST_SUMMARY_CHARS) break;
            builder.append(", ").append(next);
            shown++;
        }
        int remaining = lines.size() - shown;
        if (remaining > 0) {
            builder.append(", +").append(remaining).append(" more");
        }
        return builder.toString();
    }

    private static Component itemName(ResourceLocation id) {
        return BuiltInRegistries.ITEM.containsKey(id)
                ? BuiltInRegistries.ITEM.get(id).getDescription() : Component.literal(id.toString());
    }
}
