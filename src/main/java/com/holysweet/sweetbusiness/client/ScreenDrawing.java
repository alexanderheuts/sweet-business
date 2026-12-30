package com.holysweet.sweetbusiness.client;

import net.minecraft.client.gui.GuiGraphics;

final class ScreenDrawing {

    static final int SLOT_SIZE = 16;
    static final int TEXT_COLOR = 0x404040;
    private static final int BORDER_DARK = 0xFF373737;
    private static final int BORDER_LIGHT = 0xFFFFFFFF;
    private static final int PANEL_FILL = 0xFFC6C6C6;
    private static final int SLOT_FILL = 0xFF8B8B8B;

    private ScreenDrawing() {}

    static void drawPanel(GuiGraphics graphics, int left, int top, int width, int height) {
        graphics.fill(left, top, left + width, top + height, BORDER_DARK);
        graphics.fill(left + 1, top + 1, left + width - 1, top + height - 1, BORDER_LIGHT);
        graphics.fill(left + 3, top + 3, left + width - 3, top + height - 3, PANEL_FILL);
    }

    static void drawSlot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + SLOT_SIZE + 1, y + SLOT_SIZE + 1, BORDER_LIGHT);
        graphics.fill(x - 1, y - 1, x + SLOT_SIZE, y + SLOT_SIZE, BORDER_DARK);
        graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, SLOT_FILL);
    }
}
