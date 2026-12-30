package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Arrays;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.settings.KeyModifier;

import static dev.descrycraft.descrycraft.client.ClientMenuProbe.*;

/** Bind a free key using vanilla Controls, open the album empty-handed and restore the test profile. */
final class AlbumShortcutProbe {
    private static final InputConstants.Key TEST_KEY = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F24);
    private static final Component BINDINGS = Component.translatable("controls.keybinds");
    private KeyMapping mapping;
    private InputConstants.Key original;
    private KeyModifier modifier;
    private AbstractWidget assign;
    private int step;
    private int waiting;
    private boolean finished;

    boolean advance(Minecraft mc) {
        if (finished) return true;
        Screen screen = mc.gui.screen();
        switch (step) {
            case 0 -> {
                if (mc.player == null || mc.gameMode == null || screen != null || mc.gui.overlay() != null) return false;
                require(mc.player.getMainHandItem().isEmpty(), "Shortcut must work without a camera");
                var found = Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals("key.descrycraft.album")).toList();
                require(found.size() == 1, "Expected one album shortcut");
                mapping = found.getFirst();
                require(mapping.getDefaultKey().equals(InputConstants.UNKNOWN), "Album shortcut has a default binding");
                original = mapping.getKey();
                modifier = mapping.getKeyModifier();
                require(Arrays.stream(mc.options.keyMappings).noneMatch(k -> k != mapping && k.matches(TEST_KEY)),
                        "F24 is not free in the test profile");
                mc.pauseGame(false);
            }
            case 1 -> click(screen, Component.translatable("menu.options"));
            case 2 -> click(screen, OptionsScreen.CONTROLS);
            case 3 -> click(screen, findBindings(screen));
            case 4 -> {
                require(screen instanceof KeyBindsScreen, "Controls did not open Key Binds");
                var list = screen.children().stream().filter(KeyBindsList.class::isInstance)
                        .map(KeyBindsList.class::cast).findFirst().orElseThrow();
                var sorted = mc.options.keyMappings.clone();
                Arrays.sort(sorted);
                int index = Arrays.asList(sorted).indexOf(mapping);
                var entry = list.children().stream().filter(KeyBindsList.KeyEntry.class::isInstance)
                        .skip(index).findFirst().orElseThrow();
                list.setScrollAmount(entry.getY() - list.getY() - list.getHeight() / 2.0);
                assign = (AbstractWidget) entry.children().getFirst();
            }
            case 5 -> {
                click(screen, assign);
                require(((KeyBindsScreen) screen).selectedKey == mapping, "Wrong key binding row");
                var key = new KeyEvent(InputConstants.KEY_F24, 0, 0);
                require(screen.keyPressed(key) && screen.keyReleased(key) && mapping.matches(key),
                        "Album key did not bind through Controls");
            }
            case 6 -> {
                capture(mc, "album-binding.png");
                KeyMapping.click(TEST_KEY);
            }
            case 7 -> {
                require(screen instanceof KeyBindsScreen, "Shortcut interrupted key configuration");
                click(screen, CommonComponents.GUI_DONE);
            }
            case 8, 9 -> click(screen, CommonComponents.GUI_DONE);
            case 10 -> click(screen, Component.translatable("menu.returnToGame"));
            case 11 -> {
                require(screen == null, "Menu input leaked into the world");
                KeyMapping.click(TEST_KEY);
                KeyMapping.click(TEST_KEY);
            }
            case 12 -> {
                require(++waiting < 60, "Timed out opening the local album with its key");
                if (screen == null) return false;
                require(screen instanceof CopperAlbumScreen && screen.isPauseScreen(), "Wrong shortcut screen");
                if (!screen.getNarrationMessage().getString().endsWith(".png")) return false;
                require(mc.player.getMainHandItem().isEmpty(), "Shortcut changed the held item");
                capture(mc, "album-shortcut.png");
            }
            case 13 -> require(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 27, 0)), "Escape did not close album");
            case 14 -> {
                require(screen == null && mc.player.getMainHandItem().isEmpty(), "Shortcut queued another screen");
                mapping.setKeyModifierAndCode(modifier, original);
                KeyMapping.resetMapping();
                mc.options.save();
                require(mapping.getKey().equals(original) && mapping.getKeyModifier() == modifier, "Binding not restored");
                System.out.println("CLIENT-CHECK Controls binding, menu guard, empty-hand shortcut, Escape and restore passed");
                finished = true;
                return true;
            }
            default -> throw new AssertionError("Unexpected album shortcut step");
        }
        step++;
        return false;
    }

    private static AbstractWidget findBindings(ContainerEventHandler parent) {
        for (var child : parent.children()) {
            if (child instanceof AbstractWidget widget && widget.getMessage().equals(BINDINGS)) return widget;
            if (child instanceof ContainerEventHandler nested) {
                var button = findBindings(nested);
                if (button != null) return button;
            }
        }
        return null;
    }
}
