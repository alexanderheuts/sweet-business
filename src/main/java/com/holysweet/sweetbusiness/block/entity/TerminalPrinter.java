package com.holysweet.sweetbusiness.block.entity;

import com.holysweet.sweetbusiness.block.TerminalBlock;
import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.contract.offer.ContractOfferManager;
import com.holysweet.sweetbusiness.item.ContractItem;
import com.holysweet.sweetbusiness.progression.LedgerOwnerResolver;
import com.holysweet.sweetbusiness.util.Constants;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.UUID;

public final class TerminalPrinter {

    private TerminalPrinter() {}

    public enum Result {
        STARTED, UNAVAILABLE, INVALID_SELECTION, LOCKED_TIER, MISSING_PAPER, OUTPUT_OCCUPIED, STALE_OFFER, BUSY
    }

    public static Result start(ServerPlayer player, TerminalBlockEntity terminal, long expectedDay,
                                int offerTier, int slot, UUID expectedContractId) {
        if (!player.server.isSameThread()) throw new IllegalStateException("Terminal printing must run on the server thread");
        if (!player.isAlive() || player.isSpectator() || !terminal.isUsableBy(player)
                || !(terminal.getBlockState().getBlock() instanceof TerminalBlock block)) return Result.UNAVAILABLE;
        if (!ContractRules.isValidTier(offerTier) || slot < 0 || slot >= Constants.CONTRACT_OFFERS_PER_TIER) {
            return Result.INVALID_SELECTION;
        }
        if (offerTier > block.getTier()) return Result.LOCKED_TIER;
        if (terminal.isPrinting()) return Result.BUSY;

        var inventory = terminal.getInventory();
        if (!inventory.getStackInSlot(TerminalInventory.OUTPUT_SLOT).isEmpty()) return Result.OUTPUT_OCCUPIED;
        if (!inventory.getStackInSlot(TerminalInventory.PAPER_SLOT).is(Items.PAPER)) return Result.MISSING_PAPER;

        UUID ledgerId = LedgerOwnerResolver.resolve(player);
        var offer = ContractOfferManager.findOffer(player.server, ledgerId, expectedDay, offerTier, slot, expectedContractId);
        if (offer.isEmpty()) return Result.STALE_OFFER;

        // Prepare the item before accepting; a failure here must not consume the offer or paper.
        ItemStack printed = ContractItem.create(offer.get());
        if (ContractOfferManager.accept(player.server, ledgerId, expectedDay, offerTier, slot, expectedContractId).isEmpty()) {
            return Result.STALE_OFFER;
        }
        terminal.startPrinting(printed, new TerminalBlockEntity.PendingOffer(ledgerId, expectedDay, offerTier, slot));
        return Result.STARTED;
    }
}
