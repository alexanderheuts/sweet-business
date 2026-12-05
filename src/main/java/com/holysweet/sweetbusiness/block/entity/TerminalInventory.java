package com.holysweet.sweetbusiness.block.entity;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

public final class TerminalInventory extends ItemStackHandler {

    public static final int PAPER_SLOT = 0;
    public static final int OUTPUT_SLOT = 1;
    public static final int SLOT_COUNT = 2;
    private static final int PAPER_LIMIT = 64;

    private final Runnable changed;

    public TerminalInventory(Runnable changed) {
        super(SLOT_COUNT);
        this.changed = changed;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return slot == PAPER_SLOT && stack.is(Items.PAPER);
    }

    @Override
    public int getSlotLimit(int slot) {
        validateSlotIndex(slot);
        return slot == PAPER_SLOT ? PAPER_LIMIT : 1;
    }

    @Override
    protected void onContentsChanged(int slot) {
        changed.run();
    }
}
