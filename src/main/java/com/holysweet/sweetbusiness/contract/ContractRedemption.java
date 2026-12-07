package com.holysweet.sweetbusiness.contract;

import com.holysweet.sweetbusiness.item.ContractItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ContractRedemption {

    private ContractRedemption() {}

    public static boolean redeem(Player player, ItemStack stack) {
        if (!(player instanceof ServerPlayer)) return false;
        Contract contract = ContractItem.getContract(stack).orElse(null);
        if (contract == null || !contract.isComplete()) return false;
        var item = BuiltInRegistries.ITEM.getOptional(contract.reward().itemId()).orElse(Items.AIR);
        if (item == Items.AIR) return false;

        // Consumption also applies in creative mode: a contract can only pay out once.
        stack.shrink(1);
        int remaining = contract.reward().quantity();
        while (remaining > 0) {
            ItemStack reward = new ItemStack(item);
            int quantity = Math.min(remaining, reward.getMaxStackSize());
            reward.setCount(quantity);
            remaining -= quantity;
            giveReward(player, reward);
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        return true;
    }

    private static void giveReward(Player player, ItemStack reward) {
        player.getInventory().add(reward);
        if (!reward.isEmpty()) {
            var entity = player.drop(reward, false);
            if (entity != null) {
                entity.setNoPickUpDelay();
                entity.setTarget(player.getUUID());
            }
        }
    }
}
