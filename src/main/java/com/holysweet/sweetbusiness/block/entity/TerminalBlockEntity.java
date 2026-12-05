package com.holysweet.sweetbusiness.block.entity;

import net.minecraft.core.BlockPos;
import com.holysweet.sweetbusiness.util.Constants;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

public final class TerminalBlockEntity extends BlockEntity {

    private final TerminalInventory inventory = new TerminalInventory(this::setChanged);
    private ItemStack pendingContract = ItemStack.EMPTY;
    private ItemStack reservedPaper = ItemStack.EMPTY;
    private int printProgress;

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

    public boolean isPrinting() {
        return !pendingContract.isEmpty();
    }

    public int getPrintProgress() {
        return printProgress;
    }

    void startPrinting(ItemStack contract) {
        reservedPaper = inventory.extractItem(TerminalInventory.PAPER_SLOT, 1, false);
        pendingContract = contract;
        printProgress = 0;
        setChanged();
    }

    public void tickPrinting() {
        if (level == null || level.isClientSide || !isPrinting()) return;
        if (printProgress < Constants.CONTRACT_PRINT_TICKS) {
            printProgress++;
            setChanged();
        }
        if (printProgress == Constants.CONTRACT_PRINT_TICKS && inventory.getStackInSlot(TerminalInventory.OUTPUT_SLOT).isEmpty()) {
            ItemStack finished = pendingContract;
            pendingContract = ItemStack.EMPTY;
            reservedPaper = ItemStack.EMPTY;
            printProgress = 0;
            inventory.setStackInSlot(TerminalInventory.OUTPUT_SLOT, finished);
        }
    }

    public void dropContents() {
        if (level == null || level.isClientSide) return;
        for (int slot = 0; slot < TerminalInventory.SLOT_COUNT; slot++) {
            ItemStack stack = inventory.extractItem(slot, inventory.getStackInSlot(slot).getCount(), false);
            if (!stack.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
        if (!reservedPaper.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), reservedPaper);
        }
        // An interrupted process refunds its input, never its unfinished output.
        pendingContract = ItemStack.EMPTY;
        reservedPaper = ItemStack.EMPTY;
        printProgress = 0;
        setChanged();
    }

    @Override
    protected void loadAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.loadAdditional(tag, registries);
        CompoundTag contents = tag.getCompound("inventory").copy();
        contents.putInt("Size", TerminalInventory.SLOT_COUNT);
        inventory.deserializeNBT(registries, contents);
        pendingContract = ItemStack.parseOptional(registries, tag.getCompound("pending_contract"));
        reservedPaper = ItemStack.parseOptional(registries, tag.getCompound("reserved_paper"));
        printProgress = isPrinting() ? Math.clamp(tag.getInt("print_progress"), 0, Constants.CONTRACT_PRINT_TICKS) : 0;
    }

    @Override
    protected void saveAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("inventory", inventory.serializeNBT(registries));
        tag.put("pending_contract", pendingContract.saveOptional(registries));
        tag.put("reserved_paper", reservedPaper.saveOptional(registries));
        tag.putInt("print_progress", printProgress);
    }
}
