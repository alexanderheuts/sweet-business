package com.holysweet.sweetbusiness.menu;

import com.holysweet.sweetbusiness.block.TerminalBlock;
import com.holysweet.sweetbusiness.block.entity.TerminalBlockEntity;
import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.contract.offer.ContractOfferManager;
import com.holysweet.sweetbusiness.contract.offer.DailyContractOffers;
import com.holysweet.sweetbusiness.item.ContractItem;
import com.holysweet.sweetbusiness.util.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class TerminalMenu extends AbstractContainerMenu {

    public static final int OFFER_X = 32;
    public static final int OFFER_Y = 42;
    public static final int OFFER_SPACING = 24;

    private final SimpleContainer previews = new SimpleContainer(Constants.DAILY_CONTRACT_OFFER_COUNT);
    private final DataSlot terminalTier = DataSlot.standalone();
    private final DataSlot offersReady = DataSlot.standalone();
    private final Player owner;
    @Nullable
    private final TerminalBlockEntity terminal;
    @Nullable
    private DailyContractOffers displayedOffers;

    public TerminalMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, null, data.readVarInt());
    }

    public TerminalMenu(int id, Inventory inventory, TerminalBlockEntity terminal) {
        this(id, inventory, terminal, ((TerminalBlock) terminal.getBlockState().getBlock()).getTier());
        refreshOffers();
    }

    private TerminalMenu(int id, Inventory inventory, @Nullable TerminalBlockEntity terminal, int tier) {
        super(ModMenus.CONTRACT_TERMINAL.get(), id);
        ContractRules.validateTier(tier);
        this.owner = inventory.player;
        this.terminal = terminal;
        terminalTier.set(tier);
        addDataSlot(terminalTier);
        addDataSlot(offersReady);
        for (int offerTier = Constants.MIN_CONTRACT_TIER; offerTier <= Constants.MAX_CONTRACT_TIER; offerTier++) {
            for (int column = 0; column < Constants.CONTRACT_OFFERS_PER_TIER; column++) {
                addSlot(new Slot(previews, DailyContractOffers.slotIndex(offerTier, column),
                        OFFER_X + column * OFFER_SPACING, OFFER_Y + (offerTier - Constants.MIN_CONTRACT_TIER) * OFFER_SPACING) {
                    @Override
                    public boolean mayPlace(@NotNull ItemStack stack) {
                        return false;
                    }

                    @Override
                    public boolean mayPickup(@NotNull Player player) {
                        return false;
                    }
                });
            }
        }
    }

    public int getTerminalTier() {
        return terminalTier.get();
    }

    public boolean areOffersReady() {
        return offersReady.get() != 0;
    }

    @Override
    public void broadcastChanges() {
        refreshOffers();
        super.broadcastChanges();
    }

    private void refreshOffers() {
        if (terminal == null || !(owner instanceof ServerPlayer player) || !stillValid(player)) return;
        var current = ContractOfferManager.getOffers(player.server, player.getUUID()).orElse(null);
        if (current == displayedOffers) return;
        displayedOffers = current;
        offersReady.set(current == null ? 0 : 1);
        previews.clearContent();
        if (current == null) return;
        current.availableOffers().forEach((index, contract) -> {
            if (contract.tier() <= getTerminalTier()) previews.setItem(index, ContractItem.create(contract));
        });
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return player == owner && (terminal == null || terminal.isUsableBy(player));
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void clicked(int slot, int button, @NotNull ClickType type, @NotNull Player player) {
        // These are previews, never inventory items, including creative cloning and hotbar swaps.
    }
}
