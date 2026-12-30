package com.holysweet.sweetbusiness.block.entity;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;

final class BlockEntityAccess {

    private BlockEntityAccess() {}

    static boolean isUsableBy(BlockEntity entity, Player player) {
        var level = entity.getLevel();
        return !entity.isRemoved() && level != null && level.getPlayerByUUID(player.getUUID()) == player
                && Container.stillValidBlockEntity(entity, player);
    }
}
