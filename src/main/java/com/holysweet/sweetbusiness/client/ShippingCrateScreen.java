package com.holysweet.sweetbusiness.client;

import com.holysweet.sweetbusiness.menu.ShippingCrateMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;

public final class ShippingCrateScreen extends AbstractContainerScreen<ShippingCrateMenu> {

    public ShippingCrateScreen(ShippingCrateMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 166;
        inventoryLabelY = 72;
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ScreenDrawing.drawPanel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) {
            ScreenDrawing.drawSlot(graphics, leftPos + slot.x, topPos + slot.y);
        }
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        graphics.drawString(font, Component.translatable("screen.sweetbusiness.shipping_crate.contract"), 8, 32, ScreenDrawing.TEXT_COLOR, false);
        graphics.drawWordWrap(font, Component.translatable("screen.sweetbusiness.shipping_crate.delivery"), 8, 51, 160, ScreenDrawing.TEXT_COLOR);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
