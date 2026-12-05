package com.holysweet.sweetbusiness.menu;

import com.holysweet.sweetbusiness.block.entity.ShippingCrateBlockEntity;
import com.holysweet.sweetbusiness.block.entity.ShippingCrateInventory;
import com.holysweet.sweetbusiness.item.ContractItem;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ShippingCrateMenu extends AbstractContainerMenu {

    private static final int PLAYER_START = 1;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = HOTBAR_START + 9;
    private final Player owner;
    @Nullable
    private final ShippingCrateBlockEntity crate;

    public ShippingCrateMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public ShippingCrateMenu(int id, Inventory inventory, @Nullable ShippingCrateBlockEntity crate) {
        super(ModMenus.SHIPPING_CRATE.get(), id);
        owner = inventory.player;
        this.crate = crate;
        IItemHandler storage = crate == null ? new ShippingCrateInventory(() -> {}) : crate.getContractInventory();
        addSlot(new SlotItemHandler(storage, ShippingCrateInventory.CONTRACT_SLOT, 80, 28) {
            @Override
            public void setChanged() {
                super.setChanged();
                if (crate != null) crate.setChanged();
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 142));
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return player == owner && (crate == null || crate.isUsableBy(player));
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;
        if (index == ShippingCrateInventory.CONTRACT_SLOT) moved = moveItemStackTo(stack, PLAYER_START, PLAYER_END, true);
        else if (ContractItem.getContract(stack).isPresent()) moved = moveItemStackTo(stack, 0, PLAYER_START, false);
        else if (index < HOTBAR_START) moved = moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false);
        else moved = moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public void clicked(int slot, int button, @NotNull ClickType type, @NotNull Player player) {
        if (stillValid(player)) super.clicked(slot, button, type, player);
    }
}
