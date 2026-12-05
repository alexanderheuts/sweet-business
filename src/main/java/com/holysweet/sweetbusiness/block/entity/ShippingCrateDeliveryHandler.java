package com.holysweet.sweetbusiness.block.entity;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

/** A delivery endpoint, not storage: accepted items become contract progress immediately. */
final class ShippingCrateDeliveryHandler implements IItemHandler {

    private final ShippingCrateBlockEntity crate;

    ShippingCrateDeliveryHandler(ShippingCrateBlockEntity crate) {
        this.crate = crate;
    }

    @Override
    public int getSlots() {
        return 1;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        validateSlot(slot);
        return ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        validateSlot(slot);
        return crate.deliver(stack, simulate);
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        validateSlot(slot);
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        validateSlot(slot);
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        validateSlot(slot);
        return crate.canAcceptDelivery(stack);
    }

    private static void validateSlot(int slot) {
        if (slot != 0) throw new IndexOutOfBoundsException("Shipping crate has one delivery slot");
    }
}
