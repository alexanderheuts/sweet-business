package com.holysweet.sweetbusiness.item;

import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.ContractReward;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public final class ContractTooltip {

    private ContractTooltip() {}

    public static List<Component> details(Contract contract, boolean showProgress) {
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.translatable("tooltip.sweetbusiness.contract.tier", contract.tier())
                .withStyle(ChatFormatting.GRAY));
        for (var line : contract.lines()) {
            Component description = showProgress
                    ? Component.translatable("tooltip.sweetbusiness.contract.line", itemName(line.itemId()),
                            line.deliveredQuantity(), line.requiredQuantity())
                    : Component.translatable("tooltip.sweetbusiness.contract.request", itemName(line.itemId()),
                            line.requiredQuantity());
            tooltip.add(description.copy().withStyle(showProgress && line.isComplete() ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        Component reward = contract.reward().equals(ContractReward.DIAMOND)
                ? Component.translatable("tooltip.sweetbusiness.contract.diamond_reward", Items.DIAMOND.getDescription())
                : Component.translatable("tooltip.sweetbusiness.contract.reward", contract.reward().type().toString());
        tooltip.add(reward.copy().withStyle(ChatFormatting.GOLD));
        return List.copyOf(tooltip);
    }

    private static Component itemName(ResourceLocation id) {
        return BuiltInRegistries.ITEM.containsKey(id)
                ? BuiltInRegistries.ITEM.get(id).getDescription() : Component.literal(id.toString());
    }
}
