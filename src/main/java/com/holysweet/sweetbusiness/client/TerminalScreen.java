package com.holysweet.sweetbusiness.client;

import com.holysweet.sweetbusiness.SweetBusiness;
import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.item.ContractItem;
import com.holysweet.sweetbusiness.item.ContractTooltip;
import com.holysweet.sweetbusiness.menu.TerminalMenu;
import com.holysweet.sweetbusiness.network.PrintTerminalPayload;
import com.holysweet.sweetbusiness.util.Constants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class TerminalScreen extends AbstractContainerScreen<TerminalMenu> {

    private static final ResourceLocation GUI_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SweetBusiness.MODID, "textures/gui/contract_terminal.png");
    private static final ResourceLocation CONTRACT_ICON_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SweetBusiness.MODID, "textures/item/contract.png");
    private static final ResourceLocation PAPER_ICON_TEXTURE = ResourceLocation.withDefaultNamespace(
            "textures/item/paper.png");
    private static final int TEXTURE_SIZE = 256;
    private static final int ICON_SIZE = 16;
    private static final int SLOT_SIZE = ScreenDrawing.SLOT_SIZE;
    private static final int TEXT_COLOR = ScreenDrawing.TEXT_COLOR;
    private static final int TITLE_COLOR = 0x1E2328;
    private static final int CRT_TEXT_COLOR = 0x4CE680;
    private static final int CRT_LOCKED_TEXT_COLOR = 0x28593E;
    private static final int REFRESH_LABEL_COLOR = 0xAEB6BF;
    private static final int LOCKED_ROW_OVERLAY = 0xAA08140E;
    private static final int GRID_WIDTH = (Constants.CONTRACT_OFFERS_PER_TIER - 1) * TerminalMenu.OFFER_COLUMN_SPACING + SLOT_SIZE;
    private static final int ARROW_X = 151;
    private static final int ARROW_Y = 62;
    private static final int ARROW_WIDTH = 10;
    private static final int ARROW_HEIGHT = 16;
    private static final int ARROW_U = 198;
    private static final int ARROW_V = 0;
    private static final int SELECTION_SIZE = 20;
    private static final int SELECTION_U = 198;
    private static final int SELECTION_V = 28;
    private static final int PADLOCK_WIDTH = 10;
    private static final int PADLOCK_HEIGHT = 12;
    private static final int PADLOCK_U = 198;
    private static final int PADLOCK_V = 50;
    private static final int BUTTON_X = 119;
    private static final int BUTTON_Y = 62;
    private static final int BAY_CENTER_X = 142;
    private static final int BUTTON_U_NORMAL = 198;
    private static final int BUTTON_U_HOVER = 216;
    private static final int BUTTON_U_DISABLED = 234;
    private static final int BUTTON_V = 66;
    private static final int GHOST_ENVELOPE_U = 216;
    private static final int GHOST_V = 86;

    private int selectedOffer = -1;
    private long selectedDay;
    @Nullable
    private UUID selectedContractId;
    @Nullable
    private PrintIconButton printButton;
    @Nullable
    private Contract inspectedOffer;
    private final ContractManifestView manifestView = new ContractManifestView();

    public TerminalScreen(TerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 194;
        imageHeight = 238;
        titleLabelX = 16;
        titleLabelY = 11;
        inventoryLabelX = 16;
        inventoryLabelY = 147;
    }

    @Override
    protected void init() {
        super.init();
        printButton = addRenderableWidget(new PrintIconButton(
                leftPos + BUTTON_X, topPos + BUTTON_Y,
                Component.translatable("screen.sweetbusiness.terminal.print"),
                this::printSelected));
        updateControls();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateControls();
        if (inspectedOffer != null && !offerExists(inspectedOffer.id())) {
            inspectedOffer = null;
        }
    }

    private boolean offerExists(UUID contractId) {
        for (int index = 0; index < Constants.DAILY_CONTRACT_OFFER_COUNT; index++) {
            var contract = ContractItem.getContract(menu.slots.get(index).getItem());
            if (contract.isPresent() && contract.get().id().equals(contractId)) return true;
        }
        return false;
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
        if (inspectedOffer != null) {
            var action = manifestView.mouseClicked(mouseX, mouseY, button, width, height, inspectedOffer, false);
            if (action == ContractManifestView.Action.CLOSE) {
                inspectedOffer = null;
            }
            return true;
        }
        if (button == 0 || button == 1) {
            for (int index = 0; index < Constants.DAILY_CONTRACT_OFFER_COUNT; index++) {
                var slot = menu.slots.get(index);
                if (!isHovering(slot.x, slot.y, SLOT_SIZE, SLOT_SIZE, mouseX, mouseY)) continue;
                var contract = ContractItem.getContract(slot.getItem());
                if (button == 1) {
                    if (contract.isPresent()) {
                        inspectedOffer = contract.get();
                        manifestView.resetScroll();
                    }
                    return true;
                }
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
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inspectedOffer != null) {
            manifestView.mouseScrolled(scrollY, inspectedOffer.lines().size());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (inspectedOffer != null) {
            manifestView.mouseDragged(mouseY, height, inspectedOffer.lines().size());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (inspectedOffer != null) {
            manifestView.mouseReleased();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (inspectedOffer != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || (minecraft != null && minecraft.options.keyInventory.matches(keyCode, scanCode))) {
                inspectedOffer = null;
                return true;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.enableBlend();
        graphics.blit(GUI_TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, TEXTURE_SIZE, TEXTURE_SIZE);
        if (selectedOffer >= 0) {
            var selectedSlot = menu.slots.get(selectedOffer);
            graphics.blit(GUI_TEXTURE, leftPos + selectedSlot.x - 2, topPos + selectedSlot.y - 2,
                    SELECTION_U, SELECTION_V, SELECTION_SIZE, SELECTION_SIZE, TEXTURE_SIZE, TEXTURE_SIZE);
        }
        for (int tier = menu.getTerminalTier() + 1; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            int y = topPos + TerminalMenu.OFFER_Y + (tier - Constants.MIN_CONTRACT_TIER) * TerminalMenu.OFFER_ROW_SPACING;
            int x = leftPos + TerminalMenu.OFFER_X;
            graphics.fill(x - 1, y - 1, x + GRID_WIDTH + 1, y + SLOT_SIZE + 1, LOCKED_ROW_OVERLAY);
            graphics.blit(GUI_TEXTURE, x + TerminalMenu.OFFER_COLUMN_SPACING + 3, y + 2,
                    PADLOCK_U, PADLOCK_V, PADLOCK_WIDTH, PADLOCK_HEIGHT, TEXTURE_SIZE, TEXTURE_SIZE);
        }
        if (!menu.slots.get(TerminalMenu.PAPER_INDEX).hasItem()) {
            RenderSystem.setShaderColor(0.35F, 0.38F, 0.42F, 0.55F);
            graphics.blit(PAPER_ICON_TEXTURE, leftPos + TerminalMenu.STORAGE_X, topPos + TerminalMenu.PAPER_Y,
                    0, 0, SLOT_SIZE, SLOT_SIZE, ICON_SIZE, ICON_SIZE);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
        if (!menu.slots.get(TerminalMenu.OUTPUT_INDEX).hasItem()) {
            graphics.blit(GUI_TEXTURE, leftPos + TerminalMenu.STORAGE_X, topPos + TerminalMenu.OUTPUT_Y,
                    GHOST_ENVELOPE_U, GHOST_V, SLOT_SIZE, SLOT_SIZE, TEXTURE_SIZE, TEXTURE_SIZE);
        }
        if (menu.isPrinting()) {
            int filled = menu.getPrintProgress() * ARROW_HEIGHT / Constants.CONTRACT_PRINT_TICKS;
            if (filled > 0) {
                graphics.blit(GUI_TEXTURE, leftPos + ARROW_X, topPos + ARROW_Y,
                        ARROW_U, ARROW_V, ARROW_WIDTH, filled, TEXTURE_SIZE, TEXTURE_SIZE);
            }
        }
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        int titleX = (imageWidth - font.width(title)) / 2;
        graphics.drawString(font, title, titleX, titleLabelY, TITLE_COLOR, false);
        graphics.drawString(font, Component.translatable("screen.sweetbusiness.terminal.offers"), 23, 29, CRT_TEXT_COLOR, false);
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            int color = tier <= menu.getTerminalTier() ? CRT_TEXT_COLOR : CRT_LOCKED_TEXT_COLOR;
            graphics.drawString(font, Integer.toString(tier), 23,
                    TerminalMenu.OFFER_Y + (tier - Constants.MIN_CONTRACT_TIER) * TerminalMenu.OFFER_ROW_SPACING + 4,
                    color, false);
        }
        Component refreshLabel = Component.translatable("screen.sweetbusiness.terminal.refresh_in");
        graphics.drawString(font, refreshLabel, BAY_CENTER_X - font.width(refreshLabel) / 2, 116, REFRESH_LABEL_COLOR, false);
        String countdown = menu.areOffersReady() ? formatRefreshTime(menu.getTicksUntilRefresh()) : "--:--";
        graphics.drawString(font, countdown, BAY_CENTER_X - font.width(countdown) / 2, 128, CRT_TEXT_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT_COLOR, false);
    }

    private static String formatRefreshTime(int ticks) {
        int totalSeconds = (Math.max(0, ticks) + 19) / 20;
        return String.format("%02d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    private String unavailableMessage() {
        return menu.isEconomyBuilding() ? "screen.sweetbusiness.terminal.building" : "screen.sweetbusiness.terminal.unavailable";
    }

    @Override
    protected @NotNull List<Component> getTooltipFromContainerItem(@NotNull ItemStack stack) {
        if (hoveredSlot != null && menu.isOfferSlot(hoveredSlot.index)) {
            return ContractItem.getContract(stack).map(contract -> {
                List<Component> tooltip = new ArrayList<>(ContractTooltip.details(contract));
                if (minecraft != null) {
                    tooltip.add(Component.translatable("tooltip.sweetbusiness.contract.inspect_manifest",
                            minecraft.options.keyUse.getTranslatedKeyMessage()).withStyle(ChatFormatting.BLUE));
                }
                return List.copyOf(tooltip);
            }).orElseGet(() -> super.getTooltipFromContainerItem(stack));
        }
        return super.getTooltipFromContainerItem(stack);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        updateControls();
        if (inspectedOffer != null) {
            super.render(graphics, -1, -1, partialTick);
            graphics.flush();
            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 400.0F);
            manifestView.render(graphics, font, width, height, inspectedOffer, false, false, mouseX, mouseY);
            graphics.flush();
            graphics.pose().popPose();
            return;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (!menu.getCarried().isEmpty()) return;
        if (printButton != null && printButton.isHovered()) {
            graphics.renderTooltip(font, printButton.getMessage(), mouseX, mouseY);
            return;
        }
        if (hoveredSlot != null && !hoveredSlot.hasItem()) {
            if (hoveredSlot.index == TerminalMenu.PAPER_INDEX) {
                graphics.renderTooltip(font, Component.translatable("screen.sweetbusiness.terminal.paper"), mouseX, mouseY);
                return;
            }
            if (hoveredSlot.index == TerminalMenu.OUTPUT_INDEX) {
                graphics.renderTooltip(font, Component.translatable("screen.sweetbusiness.terminal.output"), mouseX, mouseY);
                return;
            }
        }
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

    private static final class PrintIconButton extends AbstractButton {

        private final Runnable onPress;

        private PrintIconButton(int x, int y, Component message, Runnable onPress) {
            super(x, y, ICON_SIZE, ICON_SIZE, message);
            this.onPress = onPress;
        }

        @Override
        public void onPress() {
            onPress.run();
        }

        @Override
        protected void renderWidget(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            RenderSystem.enableBlend();
            int u = !active ? BUTTON_U_DISABLED : isHoveredOrFocused() ? BUTTON_U_HOVER : BUTTON_U_NORMAL;
            graphics.blit(GUI_TEXTURE, getX(), getY(), u, BUTTON_V, width, height, TEXTURE_SIZE, TEXTURE_SIZE);
            if (!active) {
                RenderSystem.setShaderColor(0.55F, 0.55F, 0.55F, 0.7F);
            }
            graphics.blit(CONTRACT_ICON_TEXTURE, getX(), getY(), 0, 0, width, height, ICON_SIZE, ICON_SIZE);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        protected void updateWidgetNarration(@NotNull NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
