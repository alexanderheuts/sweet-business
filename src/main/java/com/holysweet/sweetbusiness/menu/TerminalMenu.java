package com.holysweet.sweetbusiness.menu;

import com.holysweet.sweetbusiness.block.TerminalBlock;
import com.holysweet.sweetbusiness.block.entity.TerminalBlockEntity;
import com.holysweet.sweetbusiness.block.entity.TerminalInventory;
import com.holysweet.sweetbusiness.block.entity.TerminalPrinter;
import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.contract.offer.ContractOfferManager;
import com.holysweet.sweetbusiness.contract.offer.DailyContractOffers;
import com.holysweet.sweetbusiness.item.ContractItem;
import com.holysweet.sweetbusiness.progression.LedgerOwnerResolver;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.build.EconomyBuildManager;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.UUID;

public final class TerminalMenu extends AbstractContainerMenu {

    public static final int OFFER_X = 33;
    public static final int OFFER_Y = 42;
    public static final int OFFER_COLUMN_SPACING = 22;
    public static final int OFFER_ROW_SPACING = 20;
    public static final int PAPER_INDEX = Constants.DAILY_CONTRACT_OFFER_COUNT;
    public static final int OUTPUT_INDEX = PAPER_INDEX + 1;
    private static final int PLAYER_START = OUTPUT_INDEX + 1;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = HOTBAR_START + 9;
    public static final int PLAYER_INVENTORY_X = 17;
    public static final int PLAYER_INVENTORY_Y = 157;
    public static final int HOTBAR_Y = 214;
    public static final int STORAGE_X = 148;
    public static final int PAPER_Y = 42;
    public static final int OUTPUT_Y = 82;

    private final SimpleContainer previews = new SimpleContainer(Constants.DAILY_CONTRACT_OFFER_COUNT);
    private final DataSlot terminalTier = DataSlot.standalone();
    private final DataSlot offersReady = DataSlot.standalone();
    private final DataSlot economyBuilding = DataSlot.standalone();
    private final DataSlot printing = DataSlot.standalone();
    private final DataSlot progress = DataSlot.standalone();
    private final DataSlot ticksUntilRefresh = DataSlot.standalone();
    private final Player owner;
    @Nullable
    private final TerminalBlockEntity terminal;
    @Nullable
    private DailyContractOffers displayedOffers;
    private long offerDay;

    public TerminalMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, null, data.readVarInt());
    }

    public TerminalMenu(int id, Inventory inventory, TerminalBlockEntity terminal) {
        this(id, inventory, terminal, ((TerminalBlock) terminal.getBlockState().getBlock()).getTier());
        refreshOffers();
        refreshPrinter();
    }

    private TerminalMenu(int id, Inventory inventory, @Nullable TerminalBlockEntity terminal, int tier) {
        super(ModMenus.CONTRACT_TERMINAL.get(), id);
        ContractRules.validateTier(tier);
        owner = inventory.player;
        this.terminal = terminal;
        terminalTier.set(tier);
        addDataSlot(terminalTier);
        addDataSlot(offersReady);
        addDataSlot(economyBuilding);
        addDataSlot(printing);
        addDataSlot(progress);
        addDataSlot(ticksUntilRefresh);
        // Vanilla menu data packets carry 16-bit values; preserve all bits of the world day.
        for (int part = 0; part < Long.BYTES / Short.BYTES; part++) {
            int shift = part * Short.SIZE;
            addDataSlot(new DataSlot() {
                @Override
                public int get() {
                    return (int) (offerDay >>> shift) & 0xFFFF;
                }

                @Override
                public void set(int value) {
                    offerDay = (offerDay & ~(0xFFFFL << shift)) | ((value & 0xFFFFL) << shift);
                }
            });
        }
        addOfferSlots();
        IItemHandler storage = terminal == null ? new TerminalInventory(() -> {}) : terminal.getInventory();
        addStorageSlot(storage, TerminalInventory.PAPER_SLOT, PAPER_Y);
        addStorageSlot(storage, TerminalInventory.OUTPUT_SLOT, OUTPUT_Y);
        MenuSlots.addPlayerInventory(inventory, PLAYER_INVENTORY_X, PLAYER_INVENTORY_Y, HOTBAR_Y, this::addSlot);
    }

    private void addOfferSlots() {
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            for (int column = 0; column < Constants.CONTRACT_OFFERS_PER_TIER; column++) {
                addSlot(new Slot(previews, DailyContractOffers.slotIndex(tier, column),
                        OFFER_X + column * OFFER_COLUMN_SPACING, OFFER_Y + (tier - Constants.MIN_CONTRACT_TIER) * OFFER_ROW_SPACING) {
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

    private void addStorageSlot(IItemHandler storage, int index, int y) {
        addSlot(new SlotItemHandler(storage, index, STORAGE_X, y) {
            @Override
            public void setChanged() {
                super.setChanged();
                // Shift-click merging can mutate a live stack without calling the handler's setter.
                if (terminal != null) terminal.setChanged();
            }
        });
    }

    public int getTerminalTier() {
        return terminalTier.get();
    }

    public boolean areOffersReady() {
        return offersReady.get() != 0;
    }

    public boolean isEconomyBuilding() {
        return economyBuilding.get() != 0;
    }

    public long getOfferDay() {
        return offerDay;
    }

    public boolean isPrinting() {
        return printing.get() != 0;
    }

    public int getPrintProgress() {
        return progress.get();
    }

    public int getTicksUntilRefresh() {
        return ticksUntilRefresh.get();
    }

    public boolean canPrint(int index) {
        return isOfferSlot(index) && areOffersReady() && !isPrinting()
                && DailyContractOffers.tierOf(index) <= getTerminalTier()
                && slots.get(index).hasItem() && slots.get(PAPER_INDEX).getItem().is(Items.PAPER)
                && !slots.get(OUTPUT_INDEX).hasItem();
    }

    public boolean isOfferSlot(int index) {
        return index >= 0 && index < Constants.DAILY_CONTRACT_OFFER_COUNT;
    }

    public void startPrinting(ServerPlayer player, long expectedDay, int index, UUID expectedContractId) {
        if (terminal == null || player != owner || !stillValid(player) || !isOfferSlot(index)) return;
        refreshOffers();
        TerminalPrinter.Result result = displayedOffers == null || displayedOffers.day() != expectedDay
                ? TerminalPrinter.Result.STALE_OFFER
                : TerminalPrinter.start(player, terminal, expectedDay,
                        DailyContractOffers.tierOf(index), DailyContractOffers.slotOf(index), expectedContractId);
        if (result != TerminalPrinter.Result.STARTED) {
            player.displayClientMessage(Component.translatable("message.sweetbusiness.terminal."
                    + result.name().toLowerCase(Locale.ROOT)), true);
        }
        broadcastChanges();
    }

    @Override
    public void broadcastChanges() {
        refreshOffers();
        refreshPrinter();
        super.broadcastChanges();
    }

    private void refreshOffers() {
        if (terminal == null || !(owner instanceof ServerPlayer player) || !stillValid(player)) return;
        economyBuilding.set(EconomyBuildManager.getInstance().isBuilding(player.server) ? 1 : 0);
        ticksUntilRefresh.set(ContractOfferManager.ticksUntilNextDay(player.server));
        var current = ContractOfferManager.getOffers(player.server, LedgerOwnerResolver.resolve(player)).orElse(null);
        if (current == displayedOffers) return;
        displayedOffers = current;
        offersReady.set(current == null ? 0 : 1);
        previews.clearContent();
        if (current == null) return;
        offerDay = current.day();
        current.availableOffers().forEach((index, contract) -> {
            if (contract.tier() <= getTerminalTier()) previews.setItem(index, ContractItem.create(contract));
        });
    }

    private void refreshPrinter() {
        if (terminal == null) return;
        printing.set(terminal.isPrinting() ? 1 : 0);
        progress.set(terminal.getPrintProgress());
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return player == owner && (terminal == null || terminal.isUsableBy(player));
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        if (!stillValid(player) || isOfferSlot(index) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = false;
        if (index == PAPER_INDEX || index == OUTPUT_INDEX) {
            moved = moveItemStackTo(stack, PLAYER_START, PLAYER_END, true);
        } else {
            if (stack.is(Items.PAPER)) {
                moved = moveItemStackTo(stack, PAPER_INDEX, PAPER_INDEX + 1, false);
            }
            if (!moved && !stack.isEmpty()) {
                moved = index < HOTBAR_START
                        ? moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false)
                        : moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false);
            }
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public boolean canTakeItemForPickAll(@NotNull ItemStack stack, @NotNull Slot slot) {
        return !isOfferSlot(slot.index) && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public void clicked(int slot, int button, @NotNull ClickType type, @NotNull Player player) {
        if (!isOfferSlot(slot) && stillValid(player)) super.clicked(slot, button, type, player);
    }
}
