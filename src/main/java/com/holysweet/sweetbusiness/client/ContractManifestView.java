package com.holysweet.sweetbusiness.client;

import com.holysweet.sweetbusiness.SweetBusiness;
import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.DeliveryLine;
import com.holysweet.sweetbusiness.item.ContractTooltip;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

final class ContractManifestView {

    enum Action {
        NONE,
        CLOSE,
        ACTION_BUTTON,
        CONSUMED
    }

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SweetBusiness.MODID, "textures/gui/contract_manifest.png");
    private static final int TEXTURE_SIZE = 256;
    private static final int PANEL_WIDTH = 212;
    private static final int PANEL_HEIGHT = 220;
    private static final int VISIBLE_ROWS = 5;
    private static final int ROW_HEIGHT = 20;
    private static final int LIST_X = 18;
    private static final int LIST_Y = 52;
    private static final int LIST_HEIGHT = VISIBLE_ROWS * ROW_HEIGHT;
    private static final int SCROLLBAR_X = 189;
    private static final int SCROLLBAR_WIDTH = 5;
    private static final int CLOSE_X = 195;
    private static final int CLOSE_Y = 11;
    private static final int CLOSE_SIZE = 11;
    private static final int CLOSE_U_NORMAL = 176;
    private static final int CLOSE_U_HOVER = 189;
    private static final int CLOSE_V = 224;
    private static final int ACTION_BUTTON_X = 138;
    private static final int ACTION_BUTTON_Y = 174;
    private static final int ACTION_BUTTON_WIDTH = 56;
    private static final int ACTION_BUTTON_HEIGHT = 18;
    private static final int ACTION_BUTTON_U_NORMAL = 0;
    private static final int ACTION_BUTTON_U_HOVER = 58;
    private static final int ACTION_BUTTON_V = 224;
    private static final int REWARD_ICON_X = 18;
    private static final int REWARD_ICON_Y = 174;

    private static final int BACKDROP_COLOR = 0x88000000;
    private static final int INK_DARK = 0x3B3026;
    private static final int INK_MUTED = 0x6B5845;
    private static final int INK_COMPLETE = 0x246B34;
    private static final int STAMP_COMPLETE = 0xA83228;
    private static final int BUTTON_TEXT = 0xF2DFB6;
    private static final int PROGRESS_TRACK = 0xFFC2A56B;
    private static final int PROGRESS_FILL = 0xFF388E3C;
    private static final int SCROLL_TRACK = 0xFFC8AC74;
    private static final int SCROLL_THUMB = 0xFF7B5F38;
    private static final int SCROLL_THUMB_HOVER = 0xFF5C4527;

    private int scrollOffset;
    private boolean draggingScrollbar;

    void resetScroll() {
        scrollOffset = 0;
        draggingScrollbar = false;
    }

    void render(GuiGraphics graphics, Font font, int screenWidth, int screenHeight,
                Contract contract, boolean showProgress, boolean interactive, int mouseX, int mouseY) {
        graphics.fill(0, 0, screenWidth, screenHeight, BACKDROP_COLOR);
        int left = panelLeft(screenWidth);
        int top = panelTop(screenHeight);
        clampScroll(contract.lines().size());

        RenderSystem.enableBlend();
        graphics.blit(TEXTURE, left, top, 0, 0, PANEL_WIDTH, PANEL_HEIGHT, TEXTURE_SIZE, TEXTURE_SIZE);

        // Close button
        boolean closeHovered = isInside(mouseX, mouseY, left + CLOSE_X, top + CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE);
        graphics.blit(TEXTURE, left + CLOSE_X, top + CLOSE_Y,
                closeHovered ? CLOSE_U_HOVER : CLOSE_U_NORMAL, CLOSE_V,
                CLOSE_SIZE, CLOSE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE);

        // Header
        graphics.drawString(font, Component.translatable("screen.sweetbusiness.manifest.title"),
                left + 18, top + 19, INK_DARK, false);
        graphics.drawString(font, Component.translatable("tooltip.sweetbusiness.contract.tier", contract.tier()),
                left + 18, top + 31, INK_MUTED, false);
        drawStatusStamp(graphics, font, left, top, contract, showProgress);

        // Itemized delivery lines
        ItemStack hoveredStack = ItemStack.EMPTY;
        List<DeliveryLine> lines = contract.lines();
        int maxNameAreaRight = lines.size() > VISIBLE_ROWS ? left + 184 : left + 191;
        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int lineIndex = scrollOffset + i;
            if (lineIndex >= lines.size()) break;
            DeliveryLine line = lines.get(lineIndex);
            int rowY = top + LIST_Y + i * ROW_HEIGHT;
            ItemStack icon = resolveIcon(line.itemId());
            graphics.renderItem(icon, left + LIST_X, rowY + 1);
            if (isInside(mouseX, mouseY, left + LIST_X, rowY + 1, 16, 16)) {
                hoveredStack = icon;
            }

            String qtyText = showProgress
                    ? ContractTooltip.formatQuantity(line.deliveredQuantity()) + " / "
                            + ContractTooltip.formatQuantity(line.requiredQuantity())
                    : "x" + ContractTooltip.formatQuantity(line.requiredQuantity());
            int qtyWidth = font.width(qtyText);
            int textColor = showProgress && line.isComplete() ? INK_COMPLETE : INK_DARK;
            graphics.drawString(font, qtyText, maxNameAreaRight - qtyWidth, rowY + 5, textColor, false);

            int nameX = left + LIST_X + 20;
            int maxNameWidth = Math.max(20, maxNameAreaRight - qtyWidth - nameX - 6);
            String nameText = truncate(font, resolveName(line.itemId()).getString(), maxNameWidth);
            graphics.drawString(font, nameText, nameX, rowY + 5, textColor, false);

            if (showProgress) {
                int barY = rowY + 16;
                int barWidth = Math.max(10, maxNameAreaRight - nameX);
                graphics.fill(nameX, barY, nameX + barWidth, barY + 2, PROGRESS_TRACK);
                float ratio = line.requiredQuantity() <= 0 ? 1.0F
                        : Mth.clamp((float) line.deliveredQuantity() / line.requiredQuantity(), 0.0F, 1.0F);
                int filled = Math.round(barWidth * ratio);
                if (filled > 0) {
                    graphics.fill(nameX, barY, nameX + filled, barY + 2, PROGRESS_FILL);
                }
            }
        }

        // Scrollbar
        if (lines.size() > VISIBLE_ROWS) {
            drawScrollbar(graphics, left + SCROLLBAR_X, top + LIST_Y, lines.size(), mouseX, mouseY);
        }

        // Footer: reward
        graphics.drawString(font, Component.translatable("screen.sweetbusiness.manifest.reward"),
                left + 18, top + 163, INK_MUTED, false);
        ItemStack rewardIcon = resolveIcon(contract.reward().itemId());
        graphics.renderItem(rewardIcon, left + REWARD_ICON_X, top + REWARD_ICON_Y);
        if (isInside(mouseX, mouseY, left + REWARD_ICON_X, top + REWARD_ICON_Y, 16, 16)) {
            hoveredStack = rewardIcon;
        }
        String rewardLabel = ContractTooltip.formatQuantity(contract.reward().quantity())
                + " × " + resolveName(contract.reward().itemId()).getString();
        int maxRewardWidth = interactive ? 94 : 154;
        graphics.drawString(font, truncate(font, rewardLabel, maxRewardWidth),
                left + REWARD_ICON_X + 20, top + REWARD_ICON_Y + 4, INK_DARK, false);

        // Footer: action button
        if (interactive) {
            int btnX = left + ACTION_BUTTON_X;
            int btnY = top + ACTION_BUTTON_Y;
            boolean btnHovered = isInside(mouseX, mouseY, btnX, btnY, ACTION_BUTTON_WIDTH, ACTION_BUTTON_HEIGHT);
            graphics.blit(TEXTURE, btnX, btnY,
                    btnHovered ? ACTION_BUTTON_U_HOVER : ACTION_BUTTON_U_NORMAL, ACTION_BUTTON_V,
                    ACTION_BUTTON_WIDTH, ACTION_BUTTON_HEIGHT, TEXTURE_SIZE, TEXTURE_SIZE);
            Component btnLabel = Component.translatable(contract.isComplete()
                    ? "screen.sweetbusiness.manifest.redeem" : "screen.sweetbusiness.manifest.deliver");
            graphics.drawString(font, btnLabel,
                    btnX + (ACTION_BUTTON_WIDTH - font.width(btnLabel)) / 2,
                    btnY + (ACTION_BUTTON_HEIGHT - font.lineHeight) / 2 + 1,
                    BUTTON_TEXT, false);
        }

        if (!hoveredStack.isEmpty()) {
            graphics.renderTooltip(font, hoveredStack, mouseX, mouseY);
        }
    }

    private void drawStatusStamp(GuiGraphics graphics, Font font, int left, int top,
                                 Contract contract, boolean showProgress) {
        Component stamp;
        int color;
        if (!showProgress) {
            stamp = Component.translatable("screen.sweetbusiness.manifest.status_offer");
            color = INK_MUTED;
        } else if (contract.isComplete()) {
            stamp = Component.translatable("screen.sweetbusiness.manifest.status_complete");
            color = STAMP_COMPLETE;
        } else {
            stamp = Component.translatable("screen.sweetbusiness.manifest.status_in_progress");
            color = INK_MUTED;
        }
        int textWidth = font.width(stamp);
        int x2 = left + 193;
        int x1 = x2 - textWidth - 8;
        int y1 = top + 27;
        int y2 = y1 + 13;
        int borderColor = 0xFF000000 | color;
        graphics.fill(x1, y1, x2, y1 + 1, borderColor);
        graphics.fill(x1, y2 - 1, x2, y2, borderColor);
        graphics.fill(x1, y1, x1 + 1, y2, borderColor);
        graphics.fill(x2 - 1, y1, x2, y2, borderColor);
        graphics.drawString(font, stamp, x1 + 4, y1 + 3, color, false);
    }

    private void drawScrollbar(GuiGraphics graphics, int x, int y, int totalLines, int mouseX, int mouseY) {
        graphics.fill(x, y, x + SCROLLBAR_WIDTH, y + LIST_HEIGHT, SCROLL_TRACK);
        int thumbHeight = Math.max(18, LIST_HEIGHT * VISIBLE_ROWS / totalLines);
        int maxScroll = totalLines - VISIBLE_ROWS;
        int thumbY = y + (LIST_HEIGHT - thumbHeight) * scrollOffset / maxScroll;
        boolean hovered = draggingScrollbar || isInside(mouseX, mouseY, x, thumbY, SCROLLBAR_WIDTH, thumbHeight);
        graphics.fill(x, thumbY, x + SCROLLBAR_WIDTH, thumbY + thumbHeight, hovered ? SCROLL_THUMB_HOVER : SCROLL_THUMB);
    }

    Action mouseClicked(double mouseX, double mouseY, int button, int screenWidth, int screenHeight,
                        Contract contract, boolean interactive) {
        if (button != 0) return Action.CONSUMED;
        int left = panelLeft(screenWidth);
        int top = panelTop(screenHeight);
        if (!isInside(mouseX, mouseY, left, top, PANEL_WIDTH, PANEL_HEIGHT)) {
            return Action.CLOSE;
        }
        if (isInside(mouseX, mouseY, left + CLOSE_X, top + CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE)) {
            return Action.CLOSE;
        }
        if (interactive && isInside(mouseX, mouseY, left + ACTION_BUTTON_X, top + ACTION_BUTTON_Y,
                ACTION_BUTTON_WIDTH, ACTION_BUTTON_HEIGHT)) {
            return Action.ACTION_BUTTON;
        }
        if (contract.lines().size() > VISIBLE_ROWS
                && isInside(mouseX, mouseY, left + SCROLLBAR_X - 2, top + LIST_Y, SCROLLBAR_WIDTH + 4, LIST_HEIGHT)) {
            draggingScrollbar = true;
            updateScrollFromMouse(mouseY, top + LIST_Y, contract.lines().size());
            return Action.CONSUMED;
        }
        return Action.CONSUMED;
    }

    boolean mouseScrolled(double scrollY, int totalLines) {
        int maxScroll = Math.max(0, totalLines - VISIBLE_ROWS);
        if (maxScroll <= 0) return false;
        int delta = scrollY > 0 ? -1 : scrollY < 0 ? 1 : 0;
        scrollOffset = Mth.clamp(scrollOffset + delta, 0, maxScroll);
        return true;
    }

    boolean mouseDragged(double mouseY, int screenHeight, int totalLines) {
        if (!draggingScrollbar || totalLines <= VISIBLE_ROWS) return false;
        updateScrollFromMouse(mouseY, panelTop(screenHeight) + LIST_Y, totalLines);
        return true;
    }

    void mouseReleased() {
        draggingScrollbar = false;
    }

    private void updateScrollFromMouse(double mouseY, int trackY, int totalLines) {
        int maxScroll = Math.max(0, totalLines - VISIBLE_ROWS);
        double ratio = Mth.clamp((mouseY - trackY) / (double) LIST_HEIGHT, 0.0, 1.0);
        scrollOffset = (int) Math.round(ratio * maxScroll);
    }

    private void clampScroll(int totalLines) {
        scrollOffset = Mth.clamp(scrollOffset, 0, Math.max(0, totalLines - VISIBLE_ROWS));
    }

    private static int panelLeft(int screenWidth) {
        return (screenWidth - PANEL_WIDTH) / 2;
    }

    private static int panelTop(int screenHeight) {
        return (screenHeight - PANEL_HEIGHT) / 2;
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static String truncate(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        String ellipsis = "...";
        int available = Math.max(0, maxWidth - font.width(ellipsis));
        return font.plainSubstrByWidth(text, available) + ellipsis;
    }

    private static ItemStack resolveIcon(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.PAPER);
        return new ItemStack(item);
    }

    private static Component resolveName(ResourceLocation id) {
        return BuiltInRegistries.ITEM.containsKey(id)
                ? BuiltInRegistries.ITEM.get(id).getDescription()
                : Component.literal(id.toString());
    }
}
