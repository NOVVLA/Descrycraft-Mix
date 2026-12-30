package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.config.DescrycraftConfig;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/** Opt-in smoke check of the actual NeoForge menus. No world, server or player required. */
@EventBusSubscriber(modid = Descrycraft.MOD_ID, value = Dist.CLIENT)
public final class ClientMenuProbe {
    private static int frames;
    private static int step;
    private static volatile boolean saving;
    private static String original;
    private static String saved;
    private static CopperPlateProbe plates;
    private static CopperItemProbe item;
    private static final Component CONFIGURE = Component.translatable("neoforge.screen.mods.button.config");

    private ClientMenuProbe() {}

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post event) throws IOException {
        Minecraft mc = Minecraft.getInstance();
        Screen screen = mc.gui.screen();
        if (++frames > (item == null ? 2400 : 7200)) {
            throw new AssertionError("Client check timed out on " + screen + " at " + step);
        }
        if (saving || mc.gui.overlay() != null || frames % 5 != 0) return;
        if (item != null) {
            if (item.advance()) finish(mc);
            return;
        }
        if (step == 0 && !(screen instanceof TitleScreen)) return;
        if (plates != null) {
            if (!plates.advance(screen)) return;
            plates = null;
        }

        System.out.println("CLIENT-CHECK step " + step + " on " + screen + " " + screen.width + "x" + screen.height);
        var accent = DescrycraftConfig.CLIENT.hudAccentColor;
        switch (step++) {
            case 0 -> {
                require(mc.gameDirectory.getCanonicalFile().getParentFile().getName().equals("client-check"),
                        "Refusing to run outside the isolated check directory");
                original = accent.get();
                mc.options.guiScale().set(2);
                click(screen, Component.translatable("menu.options"));
            }
            case 1 -> {
                require(screen.width == 320 && screen.height == 240, "Expected minimum GUI size");
                checkEntry(screen);
                capture(mc, "options-small.png");
            }
            case 2 -> click(screen, checkEntry(screen));
            case 3 -> {
                require(screen instanceof DescrycraftConfigScreen, "Options shortcut did not open the config");
                capture(mc, "settings-small.png");
            }
            case 4 -> {
                var page = page(screen);
                mc.setLastInputType(InputType.KEYBOARD_TAB);
                for (int i = 0; i < 24 && page.scrollAmount() == 0; i++) tab(screen);
                require(page.scrollAmount() > 0, "Tab did not scroll to an off-screen control");
                require(page.getFocused().getRectangle().bottom() <= page.getRectangle().bottom(),
                        "Focused control still clipped");
                click(screen, Component.translatable("descrycraft.config.tab.hud"));
                require(screen.getFocused() == null || screen.children().contains(screen.getFocused()),
                        "A detached tab retained focus");
            }
            case 5 -> {
                require(editBox(screen).getValue().equals(original), "Wrong initial accent");
                capture(mc, "settings-hud-small.png");
            }
            case 6 -> {
                mc.setLastInputType(InputType.KEYBOARD_TAB);
                for (int i = 0; i < 20 && !focusedSwatch(screen, "#4CFF9E"); i++) tab(screen);
                require(focusedSwatch(screen, "#4CFF9E"), "Could not focus a swatch using Tab");
                screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 13, 0));
                require(accent.get().equals("#4CFF9E"), "Keyboard swatch did not update the preview");
                click(screen, Component.translatable("descrycraft.config.reset"));
                require(accent.get().equals(accent.getDefault()), "Reset did not restore the default");
                editBox(screen).setValue("#F91");
                mc.options.guiScale().set(1);
            }
            case 7 -> {
                require(screen.width == 640 && screen.height == 480, "Expected wide GUI");
                require(editBox(screen).getValue().equals("#F91"), "Resize lost the draft");
                checkEarlyAlbumClose(mc, screen);
                capture(mc, "settings-hud-wide.png");
            }
            case 8 -> {
                click(screen, Component.translatable("descrycraft.config.tab.view"));
                require(accent.get().equals("#FF9911"), "Leaving the tab did not apply the draft");
                click(screen, CommonComponents.GUI_CANCEL);
                require(accent.get().equals(original), "Cancel did not roll back the previous page");
            }
            case 9 -> {
                click(screen, checkEntry(screen));
                Screen config = mc.gui.screen();
                click(config, Component.translatable("descrycraft.config.tab.hud"));
                editBox(config).setValue("#ABC");
                editBox(config).setValue("#ABC1");
            }
            case 10 -> {
                require(editBox(screen).getMessage().getString().contains("#RGB"), "Invalid input has no hint");
                capture(mc, "settings-invalid.png");
            }
            case 11 -> {
                click(screen, CommonComponents.GUI_DONE);
                require(accent.get().equals(original), "A partial edit overwrote the accent");
                var mod = ModList.get().getModContainerById(Descrycraft.MOD_ID).orElseThrow();
                var factory = IConfigScreenFactory.getForMod(mod.getModInfo()).orElseThrow();
                mc.gui.setScreen(factory.createScreen(mod, mc.gui.screen()));
            }
            case 12 -> {
                require(screen instanceof DescrycraftConfigScreen, "NeoForge config factory failed");
                click(screen, Component.translatable("descrycraft.config.tab.hud"));
                saved = original.equals("#00BBFF") ? "#7744AA" : "#00BBFF";
                editBox(screen).setValue(saved.equals("#00BBFF") ? "#0bf" : "74a");
                screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 27, 0));
            }
            case 13 -> {
                checkEntry(screen);
                require(accent.get().equals(saved), "Escape did not apply the edit");
                var path = mc.gameDirectory.toPath().resolve("config/descrycraft-client.toml");
                require(Files.readString(path).contains("accentColor = \"" + saved + "\""), "Missing saved colour");
                mc.options.guiScale().set(2);
            }
            case 14 -> {
                checkExternalChange(mc, screen);
                checkInterruptedEdit(mc, screen);
                checkDone(mc, screen);
            }
            case 15 -> {
                checkEntry(screen);
                var path = mc.gameDirectory.toPath().resolve("config/descrycraft-client.toml");
                require(Files.readString(path).contains("accentColor = \"" + original + "\""), "Done did not save");
                plates = new CopperPlateProbe(mc);
            }
            // Exercise the user's other entry point through the actual NeoForge mod list.
            // Its sidebar and details panel need more than 320 horizontal GUI pixels.
            case 16 -> mc.options.guiScale().set(1);
            case 17 -> {
                require(screen instanceof TitleScreen && screen.width == 640, "Expected a wide title screen");
                click(screen, Component.translatable("fml.menu.mods"));
            }
            case 18 -> {
                var search = screen.children().stream().filter(EditBox.class::isInstance)
                        .map(EditBox.class::cast).findFirst().orElseThrow();
                search.setValue("Descrycraft");
                require(widget(screen, CONFIGURE).isActive(), "Mod list did not offer the Descrycraft config");
            }
            case 19 -> click(screen, CONFIGURE);
            case 20 -> {
                require(screen instanceof DescrycraftConfigScreen, "Mod list opened the wrong screen");
                click(screen, CommonComponents.GUI_CANCEL);
            }
            case 21 -> {
                widget(screen, CONFIGURE);
                click(screen, CommonComponents.GUI_BACK);
                mc.options.guiScale().set(2);
            }
            case 22 -> {
                require(screen instanceof TitleScreen && screen.width == 320, "Mod list did not return to title");
                System.out.println("CLIENT-CHECK NeoForge Mods, search, Configure, Cancel and Back passed");
                if (Boolean.getBoolean("descrycraft.checkWorld")) {
                    item = new CopperItemProbe(mc);
                    item.start(screen);
                } else {
                    finish(mc);
                }
            }
        }
    }

    private static void finish(Minecraft mc) throws IOException {
        Files.writeString(mc.gameDirectory.toPath().resolve("../result.txt"), "PASSED");
        System.out.println("CLIENT-CHECK PASSED");
        mc.stop();
    }

    private static void checkEarlyAlbumClose(Minecraft mc, Screen config) {
        click(config, Component.translatable("camera.descrycraft.plate.album"));
        var album = mc.gui.screen();
        require(album instanceof CopperAlbumScreen && album.isPauseScreen(), "Expected an album over settings");
        // Close before even the directory listing can return to the main thread.
        album.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 27, 0));
        require(mc.gui.screen() == config && editBox(config).getValue().equals("#F91"),
                "Closing a loading album discarded the unsaved draft");
    }

    static Screen openHud(Minecraft mc, Screen options) {
        click(options, checkEntry(options));
        Screen config = mc.gui.screen();
        click(config, Component.translatable("descrycraft.config.tab.hud"));
        return config;
    }

    private static void checkExternalChange(Minecraft mc, Screen options) {
        var accent = DescrycraftConfig.CLIENT.hudAccentColor;
        Screen config = openHud(mc, options);
        // Simulate another client-side editor replacing a value while the menu is open.
        accent.set("#112233");
        click(config, CommonComponents.GUI_DONE);
        require(accent.get().equals("#112233"), "An untouched field replaced an external edit");
        config = openHud(mc, options);
        click(config, Component.translatable("descrycraft.config.reset"));
        accent.set(saved);
        click(config, CommonComponents.GUI_CANCEL);
        require(accent.get().equals(saved), "Cancel replaced an external edit");
    }

    private static void checkInterruptedEdit(Minecraft mc, Screen options) {
        Screen config = openHud(mc, options);
        click(config, Component.translatable("descrycraft.config.reset"));
        require(!DescrycraftConfig.CLIENT.hudAccentColor.get().equals(saved), "No edit to interrupt");
        mc.gui.setScreen(options);
        require(DescrycraftConfig.CLIENT.hudAccentColor.get().equals(saved), "Interrupted preview leaked");
    }

    private static void checkDone(Minecraft mc, Screen options) {
        Screen config = openHud(mc, options);
        editBox(config).setValue(original);
        click(config, CommonComponents.GUI_DONE);
        require(DescrycraftConfig.CLIENT.hudAccentColor.get().equals(original), "Done lost the draft");
    }

    private static void tab(Screen screen) {
        screen.keyPressed(new KeyEvent(InputConstants.KEY_TAB, '\t', 0));
    }

    private static boolean focusedSwatch(Screen screen, String rgb) {
        return page(screen).getFocused() instanceof AbstractWidget w && w.getMessage().getString().equals(rgb);
    }

    private static AbstractContainerWidget page(Screen screen) {
        return screen.children().stream().filter(AbstractContainerWidget.class::isInstance)
                .map(AbstractContainerWidget.class::cast).findFirst().orElseThrow();
    }

    static EditBox editBox(Screen screen) {
        return page(screen).children().stream().filter(EditBox.class::isInstance)
                .map(EditBox.class::cast).findFirst().orElseThrow();
    }

    private static OptionsEntry checkEntry(Screen screen) {
        require(screen instanceof OptionsScreen, "Expected the vanilla Options screen");
        List<OptionsEntry> entries = screen.children().stream().filter(OptionsEntry.class::isInstance)
                .map(OptionsEntry.class::cast).toList();
        require(entries.size() == 1 && entries.getFirst().visible, "Missing or duplicate shortcut");
        OptionsEntry entry = entries.getFirst();
        require(entry.getX() >= 0 && entry.getY() >= 0 && entry.getRight() <= screen.width
                && entry.getBottom() <= screen.height, "Shortcut out of bounds");
        for (var child : screen.children()) {
            if (child != entry && child instanceof AbstractWidget w && w.visible) {
                require(!entry.getRectangle().intersects(w.getRectangle()), "Overlapping " + w.getMessage());
            }
        }
        return entry;
    }

    static AbstractWidget widget(Screen screen, Component label) {
        // Vanilla decorates disabled buttons with a grey style. Match the translation itself.
        return screen.children().stream().filter(AbstractWidget.class::isInstance)
                .map(AbstractWidget.class::cast).filter(w -> w.getMessage().getContents().equals(label.getContents()))
                .findFirst().orElseThrow(() -> new AssertionError("Cannot find " + label));
    }

    static void click(Screen screen, Component label) {
        click(screen, widget(screen, label));
    }

    private static void click(Screen screen, AbstractWidget widget) {
        Minecraft.getInstance().setLastInputType(InputType.MOUSE);
        var mouse = new MouseButtonEvent(widget.getX() + widget.getWidth() / 2.0,
                widget.getY() + widget.getHeight() / 2.0, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        require(screen.mouseClicked(mouse, false), "Unable to click " + widget.getMessage());
        screen.mouseReleased(mouse);
    }

    static void capture(Minecraft mc, String name) {
        saving = true;
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, message -> {
            System.out.println("CLIENT-CHECK " + message.getString());
            saving = false;
        });
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
