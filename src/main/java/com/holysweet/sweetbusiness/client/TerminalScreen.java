package com.holysweet.sweetbusiness.client;

import com.holysweet.sweetbusiness.menu.TerminalMenu;
import com.holysweet.sweetbusiness.item.ContractItem;
import com.holysweet.sweetbusiness.item.ContractTooltip;
import com.holysweet.sweetbusiness.util.Constants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class TerminalScreen extends AbstractContainerScreen<TerminalMenu> {

    private static final int SLOT_SIZE = 16;
    private static final int TEXT_COLOR = 0x404040;
    private static final int GRID_WIDTH = (Constants.CONTRACT_OFFERS_PER_TIER - 1) * TerminalMenu.OFFER_SPACING + SLOT_SIZE;
    private static final ItemStack LOCK_ICON = new ItemStack(Items.BARRIER);

    public TerminalScreen(TerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 246;
        imageHeight = 186;
        titleLabelX = 12;
        titleLabelY = 10;
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF373737);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFFFFFFFF);
        graphics.fill(leftPos + 3, topPos + 3, leftPos + imageWidth - 3, topPos + imageHeight - 3, 0xFFC6C6C6);
        graphics.fill(leftPos + 112, topPos + 27, leftPos + imageWidth - 12, topPos + 157, 0xFFB5B5B5);
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            int y = topPos + TerminalMenu.OFFER_Y + (tier - Constants.MIN_CONTRACT_TIER) * TerminalMenu.OFFER_SPACING;
            for (int column = 0; column < Constants.CONTRACT_OFFERS_PER_TIER; column++) {
                int x = leftPos + TerminalMenu.OFFER_X + column * TerminalMenu.OFFER_SPACING;
                graphics.fill(x - 1, y - 1, x + SLOT_SIZE + 1, y + SLOT_SIZE + 1, 0xFFFFFFFF);
                graphics.fill(x - 1, y - 1, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF373737);
                graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF8B8B8B);
            }
            if (tier > menu.getTerminalTier()) {
                int x = leftPos + TerminalMenu.OFFER_X;
                graphics.fill(x - 1, y - 1, x + GRID_WIDTH + 1, y + SLOT_SIZE + 1, 0xBB373737);
                graphics.renderItem(LOCK_ICON, x + TerminalMenu.OFFER_SPACING, y);
            }
        }
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, TEXT_COLOR, false);
        graphics.drawString(font, Component.translatable("screen.sweetbusiness.terminal.offers"), 16, 27, TEXT_COLOR, false);
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            graphics.drawString(font, Integer.toString(tier), 18,
                    TerminalMenu.OFFER_Y + (tier - Constants.MIN_CONTRACT_TIER) * TerminalMenu.OFFER_SPACING + 4,
                    TEXT_COLOR, false);
        }
        graphics.drawWordWrap(font, Component.translatable("screen.sweetbusiness.terminal.tier", menu.getTerminalTier()),
                120, 35, 106, TEXT_COLOR);
        graphics.drawWordWrap(font, Component.translatable(menu.areOffersReady()
                        ? "screen.sweetbusiness.terminal.hover" : "screen.sweetbusiness.terminal.unavailable"),
                120, 60, 106, TEXT_COLOR);
        graphics.drawWordWrap(font, Component.translatable("screen.sweetbusiness.terminal.refresh"), 16, 165, imageWidth - 32, TEXT_COLOR);
    }

    @Override
    protected @NotNull List<Component> getTooltipFromContainerItem(@NotNull ItemStack stack) {
        return ContractItem.getContract(stack).map(contract -> ContractTooltip.details(contract, false))
                .orElseGet(() -> super.getTooltipFromContainerItem(stack));
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        if (x < TerminalMenu.OFFER_X - 1 || x >= TerminalMenu.OFFER_X + GRID_WIDTH + 1) return;
        for (int tier = menu.getTerminalTier() + 1; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            int rowY = TerminalMenu.OFFER_Y + (tier - Constants.MIN_CONTRACT_TIER) * TerminalMenu.OFFER_SPACING;
            if (y >= rowY - 1 && y < rowY + SLOT_SIZE + 1) {
                graphics.renderTooltip(font, Component.translatable("screen.sweetbusiness.terminal.locked", tier), mouseX, mouseY);
                return;
            }
        }
        if (hoveredSlot != null && !hoveredSlot.hasItem()) {
            graphics.renderTooltip(font, Component.translatable(menu.areOffersReady()
                    ? "screen.sweetbusiness.terminal.empty" : "screen.sweetbusiness.terminal.unavailable"), mouseX, mouseY);
        }
    }
}
