package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

import static dev.descrycraft.descrycraft.client.ClientMenuProbe.*;

/** Exercise only the local PNG viewer, with the real screen input methods. */
final class CopperDetailProbe {
    static final Component OPEN = Component.translatable("camera.descrycraft.detail.open");
    private static final Component FIT = Component.translatable("camera.descrycraft.detail.fit");
    private static final Component IN = Component.translatable("camera.descrycraft.detail.in");
    private static final Component OUT = Component.translatable("camera.descrycraft.detail.out");

    private CopperDetailProbe() {}

    static void open(Minecraft mc, Screen parent) {
        click(parent, OPEN);
        var screen = mc.gui.screen();
        require(screen instanceof CopperDetailScreen && screen.isPauseScreen() == parent.isPauseScreen(),
                "Zoom lost the album's pause policy");
        scale(screen, 200);
        click(screen, FIT);
        scale(screen, 100);
        require(!widget(screen, OUT).active && !widget(screen, FIT).active, "Zoom out below fit");
        int x = screen.width / 2, y = (screen.height - 24) / 2;
        require(screen.mouseScrolled(x, y, 0, 1), "Wheel did not zoom the image");
        scale(screen, 150);
        click(screen, IN);
        scale(screen, 200);
        require(screen.keyPressed(new KeyEvent(InputConstants.KEY_EQUALS, 0, 0)), "Missing + shortcut");
        scale(screen, 300);
        var left = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
        var drag = new MouseButtonEvent(x + 42, y + 28, left);
        require(screen.mouseClicked(new MouseButtonEvent(x, y, left), false)
                && screen.mouseDragged(drag, 42, 28) && screen.mouseReleased(drag)
                && !screen.mouseDragged(drag, 42, 28), "Invalid drag lifetime");
        require(screen.keyPressed(new KeyEvent(InputConstants.KEY_LEFT, 0, 0)), "Missing arrow shortcut");
        require(!screen.mouseScrolled(0, 0, 0, 1), "Wheel outside the photo changed its scale");
    }

    static void close(Screen screen) {
        scale(screen, 300);
        require(screen.keyPressed(new KeyEvent(InputConstants.KEY_HOME, 0, 0)), "Missing fit shortcut");
        scale(screen, 100);
        require(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 27, 0)), "Cannot exit zoom with Escape");
    }

    private static void scale(Screen screen, int expected) {
        String text = screen.getNarrationMessage().getString();
        require(text.contains(expected + "%") && !text.contains("%%"), "Incorrect zoom narration " + text);
    }
}
