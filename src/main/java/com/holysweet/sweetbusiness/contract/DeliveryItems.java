package com.holysweet.sweetbusiness.contract;

import net.minecraft.world.item.ItemStack;

public final class DeliveryItems {

    private DeliveryItems() {}

    public static boolean isUnmodified(ItemStack stack) {
        return !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance());
    }
}
