package com.holysweet.sweetbusiness.block.entity;

import com.holysweet.sweetbusiness.contract.ContractManager;
import com.holysweet.sweetbusiness.contract.DeliveryItems;
import com.holysweet.sweetbusiness.item.ContractItem;
import com.holysweet.sweetbusiness.item.ModDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

public final class ShippingCrateBlockEntity extends BlockEntity {

    private final ShippingCrateInventory contractSlot = new ShippingCrateInventory(this::setChanged);
    private final IItemHandler deliveryHandler = new ShippingCrateDeliveryHandler(this);

    public ShippingCrateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHIPPING_CRATE.get(), pos, state);
    }

    public IItemHandler getContractInventory() {
        return contractSlot;
    }

    public IItemHandler getDeliveryHandler() {
        return deliveryHandler;
    }

    public boolean isUsableBy(Player player) {
        return !isRemoved() && level != null && level.getPlayerByUUID(player.getUUID()) == player
                && Container.stillValidBlockEntity(this, player);
    }

    boolean canAcceptDelivery(ItemStack offered) {
        if (isRemoved() || level == null || level.isClientSide
                || !level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(worldPosition.getX()),
                        SectionPos.blockToSectionCoord(worldPosition.getZ()))
                || level.getBlockEntity(worldPosition) != this || !DeliveryItems.isUnmodified(offered)) return false;
        var id = BuiltInRegistries.ITEM.getKey(offered.getItem());
        return ContractItem.getContract(contractSlot.getStackInSlot(ShippingCrateInventory.CONTRACT_SLOT))
                .filter(contract -> contract.lines().stream().anyMatch(line -> line.itemId().equals(id) && !line.isComplete()))
                .isPresent();
    }

    ItemStack deliver(ItemStack offered, boolean simulate) {
        if (!canAcceptDelivery(offered)) return offered;
        ItemStack stored = contractSlot.getStackInSlot(ShippingCrateInventory.CONTRACT_SLOT);
        var contract = ContractItem.getContract(stored).orElseThrow();
        var id = BuiltInRegistries.ITEM.getKey(offered.getItem());
        var result = ContractManager.deliver(contract, id, offered.getCount());
        int accepted = result.acceptedQuantity(id);
        if (!simulate && accepted > 0) {
            ItemStack updated = stored.copy();
            updated.set(ModDataComponents.CONTRACT.get(), result.contract());
            contractSlot.setStackInSlot(ShippingCrateInventory.CONTRACT_SLOT, updated);
        }
        return accepted == offered.getCount() ? ItemStack.EMPTY : offered.copyWithCount(offered.getCount() - accepted);
    }

    public void dropContract() {
        if (level == null || level.isClientSide) return;
        ItemStack stack = contractSlot.extractItem(ShippingCrateInventory.CONTRACT_SLOT, 1, false);
        if (!stack.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
    }

    @Override
    protected void loadAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.loadAdditional(tag, registries);
        CompoundTag contents = tag.getCompound("contract_slot").copy();
        contents.putInt("Size", 1);
        contractSlot.deserializeNBT(registries, contents);
    }

    @Override
    protected void saveAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("contract_slot", contractSlot.serializeNBT(registries));
    }
}
