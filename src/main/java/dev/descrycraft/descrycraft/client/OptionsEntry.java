package dev.descrycraft.descrycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** A screen-owned shortcut. Keeping this button in a static field would retain the parent screen. */
final class OptionsEntry extends Button.Plain {
    private static final int GAP = 4;
    private static final Component LABEL = Component.translatable("descrycraft.config.button");

    OptionsEntry(OptionsScreen options) {
        super(0, 0, DEFAULT_WIDTH, DEFAULT_HEIGHT, LABEL,
                b -> Minecraft.getInstance().gui.setScreen(new DescrycraftConfigScreen(options)),
                ignored -> wrapDefaultNarrationMessage(LABEL));
        setTooltip(Tooltip.create(LABEL));
        reposition(options);
    }

    void reposition(OptionsScreen screen) {
        AbstractWidget title = null;
        Button last = null;
        for (var child : screen.children()) {
            if (!(child instanceof AbstractWidget widget) || widget == this || !widget.visible) continue;
            if (screen.getTitle().equals(widget.getMessage())) title = widget;
            if (widget instanceof Button button && !CommonComponents.GUI_DONE.equals(button.getMessage())
                    && button.getWidth() == DEFAULT_WIDTH && button.getX() >= screen.width / 2
                    && (last == null || button.getY() > last.getY())) {
                last = button;
            }
        }

        // The normal slot below the grid overlaps Done at high GUI scales. Check the full
        // rectangle against other mods' buttons as well, without moving anyone else's widgets.
        if (last != null && place(screen, last.getX(), last.getBottom() + GAP, last.getWidth())) return;
        int edge = last != null ? last.getRight() : screen.width - GAP;
        int start = title == null ? screen.width / 2 + 40 : title.getRight() + 8;
        int y = title == null ? GAP : Math.max(2, title.getY() + (title.getHeight() - DEFAULT_HEIGHT) / 2);
        int available = Math.min(DEFAULT_WIDTH, edge - start);
        if (available >= 60 && (place(screen, edge - available, y, available)
                || place(screen, screen.width - edge, y, available))) return;

        // A heavily customized options screen may only have a small free corner. The full
        // name remains available by tooltip, narration and in NeoForge's Mods menu.
        visible = place(screen, screen.width - 34, GAP, 30) || place(screen, GAP, GAP, 30);
    }

    private boolean place(OptionsScreen screen, int x, int y, int width) {
        if (x < 0 || y < 0 || x + width > screen.width || y + DEFAULT_HEIGHT > screen.height) return false;
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget != this && widget.visible
                    && widget.getX() < x + width + 1 && widget.getRight() > x - 1
                    && widget.getY() < y + DEFAULT_HEIGHT + 1 && widget.getBottom() > y - 1) return false;
        }
        if (getWidth() != width) setMessage(width < 60 ? Component.literal("DC") : LABEL);
        setRectangle(width, DEFAULT_HEIGHT, x, y);
        visible = true;
        return true;
    }
}
