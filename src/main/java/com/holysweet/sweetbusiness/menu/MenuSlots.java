package com.holysweet.sweetbusiness.menu;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.function.Consumer;

final class MenuSlots {

    private MenuSlots() {}

    static void addPlayerInventory(Inventory inventory, int x, int inventoryY, int hotbarY, Consumer<Slot> addSlot) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot.accept(new Slot(inventory, column + row * 9 + 9, x + column * 18, inventoryY + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot.accept(new Slot(inventory, column, x + column * 18, hotbarY));
        }
    }
}
