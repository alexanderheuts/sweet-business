package com.holysweet.sweetbusiness.block.entity;

import com.holysweet.sweetbusiness.item.ContractItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

public final class ShippingCrateInventory extends ItemStackHandler {

    public static final int CONTRACT_SLOT = 0;
    private final Runnable changed;

    public ShippingCrateInventory(Runnable changed) {
        super(1);
        this.changed = changed;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        validateSlotIndex(slot);
        return ContractItem.getContract(stack).isPresent();
    }

    @Override
    public int getSlotLimit(int slot) {
        validateSlotIndex(slot);
        return 1;
    }

    @Override
    protected void onContentsChanged(int slot) {
        changed.run();
    }
}
