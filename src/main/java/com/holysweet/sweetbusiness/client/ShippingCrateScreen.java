package com.holysweet.sweetbusiness.client;

import com.holysweet.sweetbusiness.SweetBusiness;
import com.holysweet.sweetbusiness.block.entity.ShippingCrateInventory;
import com.holysweet.sweetbusiness.menu.ShippingCrateMenu;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;

public final class ShippingCrateScreen extends AbstractContainerScreen<ShippingCrateMenu> {

    private static final ResourceLocation GUI_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SweetBusiness.MODID, "textures/gui/shipping_crate.png");
    private static final int TEXTURE_SIZE = 256;
    private static final int GHOST_ENVELOPE_U = 198;
    private static final int GHOST_ENVELOPE_V = 0;
    private static final int TITLE_COLOR = 0x1E2328;
    private static final int DELIVERY_TEXT_COLOR = 0xAEB6BF;
    private static final int INFO_X = 66;
    private static final int INFO_MAX_WIDTH = 104;
    private static final int BAY_CENTER_Y = 48;

    public ShippingCrateScreen(ShippingCrateMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 194;
        imageHeight = 166;
        titleLabelY = 11;
        inventoryLabelX = 16;
        inventoryLabelY = 75;
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.enableBlend();
        graphics.blit(GUI_TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, TEXTURE_SIZE, TEXTURE_SIZE);
        if (!menu.slots.get(ShippingCrateInventory.CONTRACT_SLOT).hasItem()) {
            graphics.blit(GUI_TEXTURE, leftPos + ShippingCrateMenu.CONTRACT_SLOT_X, topPos + ShippingCrateMenu.CONTRACT_SLOT_Y,
                    GHOST_ENVELOPE_U, GHOST_ENVELOPE_V, ScreenDrawing.SLOT_SIZE, ScreenDrawing.SLOT_SIZE,
                    TEXTURE_SIZE, TEXTURE_SIZE);
        }
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        int titleX = (imageWidth - font.width(title)) / 2;
        graphics.drawString(font, title, titleX, titleLabelY, TITLE_COLOR, false);
        var lines = font.split(Component.translatable("screen.sweetbusiness.shipping_crate.delivery"), INFO_MAX_WIDTH);
        int textHeight = lines.size() * font.lineHeight;
        int y = BAY_CENTER_Y - textHeight / 2;
        for (var line : lines) {
            graphics.drawString(font, line, INFO_X, y, DELIVERY_TEXT_COLOR, false);
            y += font.lineHeight;
        }
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, ScreenDrawing.TEXT_COLOR, false);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty() && hoveredSlot != null
                && hoveredSlot.index == ShippingCrateInventory.CONTRACT_SLOT && !hoveredSlot.hasItem()) {
            graphics.renderTooltip(font, Component.translatable("screen.sweetbusiness.shipping_crate.contract"), mouseX, mouseY);
        }
    }
}
