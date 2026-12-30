package com.holysweet.sweetbusiness.block.entity;

import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.ContractManager;
import com.holysweet.sweetbusiness.contract.DeliveryItems;
import com.holysweet.sweetbusiness.integration.DisplayIntegrations;
import com.holysweet.sweetbusiness.item.ContractItem;
import com.holysweet.sweetbusiness.item.ModDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

public final class ShippingCrateBlockEntity extends BlockEntity {

    private static final int COMPARATOR_MAX = 15;
    private static final int COMPARATOR_INCOMPLETE_RANGE = 14;
    private static final long DELIVERY_FEEDBACK_COOLDOWN_TICKS = 6L;

    private final ShippingCrateInventory contractSlot = new ShippingCrateInventory(this::onContractChanged);
    private final IItemHandler deliveryHandler = new ShippingCrateDeliveryHandler(this);
    private long lastDeliveryFeedbackTick = Long.MIN_VALUE;

    public ShippingCrateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHIPPING_CRATE.get(), pos, state);
    }

    public IItemHandler getContractInventory() {
        return contractSlot;
    }

    public IItemHandler getDeliveryHandler() {
        return deliveryHandler;
    }

    public Optional<Contract> getContract() {
        return ContractItem.getContract(contractSlot.getStackInSlot(ShippingCrateInventory.CONTRACT_SLOT));
    }

    public int getComparatorSignal() {
        Contract contract = getContract().orElse(null);
        if (contract == null) return 0;
        if (contract.isComplete()) return COMPARATOR_MAX;
        return Math.min(COMPARATOR_INCOMPLETE_RANGE,
                1 + (int) Math.floor(contract.completionProgress() * COMPARATOR_INCOMPLETE_RANGE));
    }

    private void onContractChanged() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            DisplayIntegrations.notifyBlockChanged(level, worldPosition);
        }
    }

    public boolean isUsableBy(Player player) {
        return BlockEntityAccess.isUsableBy(this, player);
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
            boolean completedNow = !contract.isComplete() && result.contract().isComplete();
            ItemStack updated = stored.copy();
            updated.set(ModDataComponents.CONTRACT.get(), result.contract());
            contractSlot.setStackInSlot(ShippingCrateInventory.CONTRACT_SLOT, updated);
            emitDeliveryFeedback(completedNow);
        }
        return accepted == offered.getCount() ? ItemStack.EMPTY : offered.copyWithCount(offered.getCount() - accepted);
    }

    private void emitDeliveryFeedback(boolean completed) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        double x = worldPosition.getX() + 0.5;
        double y = worldPosition.getY() + 1.05;
        double z = worldPosition.getZ() + 0.5;
        if (completed) {
            serverLevel.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.BLOCKS, 0.65F, 1.25F);
            serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 8, 0.3, 0.15, 0.3, 0.02);
            return;
        }
        long now = serverLevel.getGameTime();
        if (now - lastDeliveryFeedbackTick < DELIVERY_FEEDBACK_COOLDOWN_TICKS) return;
        lastDeliveryFeedbackTick = now;
        serverLevel.playSound(null, worldPosition, SoundEvents.BUNDLE_INSERT,
                SoundSource.BLOCKS, 0.45F, 1.0F + serverLevel.random.nextFloat() * 0.2F);
        serverLevel.sendParticles(ParticleTypes.POOF, x, y, z, 2, 0.25, 0.1, 0.25, 0.01);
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
