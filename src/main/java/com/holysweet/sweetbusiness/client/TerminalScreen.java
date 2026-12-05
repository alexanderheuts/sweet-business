package com.holysweet.sweetbusiness.client;

import com.holysweet.sweetbusiness.menu.TerminalMenu;
import com.holysweet.sweetbusiness.item.ContractItem;
import com.holysweet.sweetbusiness.item.ContractTooltip;
import com.holysweet.sweetbusiness.network.PrintTerminalPayload;
import com.holysweet.sweetbusiness.util.Constants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public final class TerminalScreen extends AbstractContainerScreen<TerminalMenu> {

    private static final int SLOT_SIZE = 16;
    private static final int TEXT_COLOR = 0x404040;
    private static final int GRID_WIDTH = (Constants.CONTRACT_OFFERS_PER_TIER - 1) * TerminalMenu.OFFER_COLUMN_SPACING + SLOT_SIZE;
    private static final ItemStack LOCK_ICON = new ItemStack(Items.BARRIER);
    private int selectedOffer = -1;
    private long selectedDay;
    @Nullable
    private UUID selectedContractId;
    @Nullable
    private Button printButton;

    public TerminalScreen(TerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 246;
        imageHeight = 240;
        titleLabelX = 12;
        titleLabelY = 10;
        inventoryLabelX = TerminalMenu.PLAYER_INVENTORY_X;
        inventoryLabelY = 146;
    }

    @Override
    protected void init() {
        super.init();
        printButton = addRenderableWidget(Button.builder(Component.translatable("screen.sweetbusiness.terminal.print"),
                button -> printSelected()).bounds(leftPos + 171, topPos + 73, 61, 20).build());
        updateControls();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateControls();
    }

    private void updateControls() {
        if (selectedOffer >= 0) {
            var contract = ContractItem.getContract(menu.slots.get(selectedOffer).getItem());
            if (selectedDay != menu.getOfferDay() || contract.isEmpty() || !contract.get().id().equals(selectedContractId)) {
                clearSelection();
            }
        }
        if (printButton != null) {
            printButton.active = selectedContractId != null && menu.canPrint(selectedOffer);
            printButton.setMessage(Component.translatable(menu.isPrinting()
                    ? "screen.sweetbusiness.terminal.printing" : "screen.sweetbusiness.terminal.print"));
        }
    }

    private void clearSelection() {
        selectedOffer = -1;
        selectedContractId = null;
    }

    private void printSelected() {
        updateControls();
        if (selectedContractId == null || !menu.canPrint(selectedOffer)) return;
        PacketDistributor.sendToServer(new PrintTerminalPayload(menu.containerId, selectedDay, selectedOffer, selectedContractId));
        clearSelection();
        updateControls();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int index = 0; index < Constants.DAILY_CONTRACT_OFFER_COUNT; index++) {
                var slot = menu.slots.get(index);
                if (!isHovering(slot.x, slot.y, SLOT_SIZE, SLOT_SIZE, mouseX, mouseY)) continue;
                var contract = ContractItem.getContract(slot.getItem());
                if (contract.isPresent()) {
                    selectedOffer = index;
                    selectedDay = menu.getOfferDay();
                    selectedContractId = contract.get().id();
                } else clearSelection();
                updateControls();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF373737);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFFFFFFFF);
        graphics.fill(leftPos + 3, topPos + 3, leftPos + imageWidth - 3, topPos + imageHeight - 3, 0xFFC6C6C6);
        graphics.fill(leftPos + 112, topPos + 27, leftPos + imageWidth - 12, topPos + 130, 0xFFB5B5B5);
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            int y = topPos + TerminalMenu.OFFER_Y + (tier - Constants.MIN_CONTRACT_TIER) * TerminalMenu.OFFER_ROW_SPACING;
            for (int column = 0; column < Constants.CONTRACT_OFFERS_PER_TIER; column++) {
                int x = leftPos + TerminalMenu.OFFER_X + column * TerminalMenu.OFFER_COLUMN_SPACING;
                if ((tier - Constants.MIN_CONTRACT_TIER) * Constants.CONTRACT_OFFERS_PER_TIER + column == selectedOffer) {
                    graphics.fill(x - 2, y - 2, x + SLOT_SIZE + 2, y + SLOT_SIZE + 2, 0xFFFFD35A);
                }
                drawSlot(graphics, x, y);
            }
            if (tier > menu.getTerminalTier()) {
                int x = leftPos + TerminalMenu.OFFER_X;
                graphics.fill(x - 1, y - 1, x + GRID_WIDTH + 1, y + SLOT_SIZE + 1, 0xBB373737);
                graphics.renderItem(LOCK_ICON, x + TerminalMenu.OFFER_COLUMN_SPACING, y);
            }
        }
        for (int index = TerminalMenu.PAPER_INDEX; index < menu.slots.size(); index++) {
            var slot = menu.slots.get(index);
            drawSlot(graphics, leftPos + slot.x, topPos + slot.y);
        }
        drawProgressArrow(graphics);
    }

    private static void drawSlot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + SLOT_SIZE + 1, y + SLOT_SIZE + 1, 0xFFFFFFFF);
        graphics.fill(x - 1, y - 1, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF373737);
        graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF8B8B8B);
    }

    private void drawProgressArrow(GuiGraphics graphics) {
        int x = leftPos + 148;
        int y = topPos + 65;
        graphics.fill(x - 2, y, x + 2, y + 22, 0xFF777777);
        graphics.fill(x - 6, y + 20, x + 6, y + 23, 0xFF777777);
        graphics.fill(x - 4, y + 23, x + 4, y + 26, 0xFF777777);
        graphics.fill(x - 2, y + 26, x + 2, y + 29, 0xFF777777);
        int filled = menu.getPrintProgress() * 22 / Constants.CONTRACT_PRINT_TICKS;
        if (menu.isPrinting()) graphics.fill(x - 2, y, x + 2, y + filled, 0xFF66AA66);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, TEXT_COLOR, false);
        graphics.drawString(font, Component.translatable("screen.sweetbusiness.terminal.offers"), 16, 23, TEXT_COLOR, false);
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            graphics.drawString(font, Integer.toString(tier), 18,
                    TerminalMenu.OFFER_Y + (tier - Constants.MIN_CONTRACT_TIER) * TerminalMenu.OFFER_ROW_SPACING + 4,
                    TEXT_COLOR, false);
        }
        graphics.drawString(font, Component.translatable("screen.sweetbusiness.terminal.tier", menu.getTerminalTier()),
                120, 29, TEXT_COLOR, false);
        graphics.drawString(font, Component.translatable("screen.sweetbusiness.terminal.paper"), 164, 47, TEXT_COLOR, false);
        graphics.drawString(font, Component.translatable("screen.sweetbusiness.terminal.output"), 164, 109, TEXT_COLOR, false);
        graphics.drawString(font, Component.translatable(menu.areOffersReady()
                        ? "screen.sweetbusiness.terminal.refresh" : unavailableMessage()),
                16, 134, TEXT_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT_COLOR, false);
    }

    private String unavailableMessage() {
        return menu.isEconomyBuilding() ? "screen.sweetbusiness.terminal.building" : "screen.sweetbusiness.terminal.unavailable";
    }

    @Override
    protected @NotNull List<Component> getTooltipFromContainerItem(@NotNull ItemStack stack) {
        if (hoveredSlot != null && menu.isOfferSlot(hoveredSlot.index)) {
            return ContractItem.getContract(stack).map(contract -> ContractTooltip.details(contract, false))
                    .orElseGet(() -> super.getTooltipFromContainerItem(stack));
        }
        return super.getTooltipFromContainerItem(stack);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        updateControls();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        if (x < TerminalMenu.OFFER_X - 1 || x >= TerminalMenu.OFFER_X + GRID_WIDTH + 1) return;
        for (int tier = menu.getTerminalTier() + 1; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            int rowY = TerminalMenu.OFFER_Y + (tier - Constants.MIN_CONTRACT_TIER) * TerminalMenu.OFFER_ROW_SPACING;
            if (y >= rowY - 1 && y < rowY + SLOT_SIZE + 1) {
                graphics.renderTooltip(font, Component.translatable("screen.sweetbusiness.terminal.locked", tier), mouseX, mouseY);
                return;
            }
        }
        if (hoveredSlot != null && menu.isOfferSlot(hoveredSlot.index) && !hoveredSlot.hasItem()) {
            graphics.renderTooltip(font, Component.translatable(menu.areOffersReady()
                    ? "screen.sweetbusiness.terminal.empty" : unavailableMessage()), mouseX, mouseY);
        }
    }
}