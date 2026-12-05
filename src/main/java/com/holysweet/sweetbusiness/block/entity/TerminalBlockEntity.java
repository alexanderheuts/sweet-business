package com.holysweet.sweetbusiness.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

public final class TerminalBlockEntity extends BlockEntity {

    public static final int PAPER_SLOT = 0;
    public static final int OUTPUT_SLOT = 1;
    private static final int SLOT_COUNT = 2;
    private static final int PAPER_LIMIT = 64;

    private final ItemStackHandler inventory = new ItemStackHandler(SLOT_COUNT) {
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
            setChanged();
        }
    };

    public TerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTRACT_TERMINAL.get(), pos, state);
    }

    public IItemHandler getInventory() {
        return inventory;
    }

    public boolean isUsableBy(Player player) {
        return !isRemoved() && level != null && level.getPlayerByUUID(player.getUUID()) == player
                && Container.stillValidBlockEntity(this, player);
    }

    void finishPrinting(ItemStack contract) {
        inventory.extractItem(PAPER_SLOT, 1, false);
        inventory.setStackInSlot(OUTPUT_SLOT, contract);
    }

    public void dropContents() {
        if (level == null || level.isClientSide) return;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            ItemStack stack = inventory.extractItem(slot, inventory.getStackInSlot(slot).getCount(), false);
            if (!stack.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }

    @Override
    protected void loadAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.loadAdditional(tag, registries);
        CompoundTag contents = tag.getCompound("inventory").copy();
        contents.putInt("Size", SLOT_COUNT);
        inventory.deserializeNBT(registries, contents);
    }

    @Override
    protected void saveAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("inventory", inventory.serializeNBT(registries));
    }
}
