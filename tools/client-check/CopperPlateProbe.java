package dev.descrycraft.descrycraft.client;

import com.google.common.primitives.ImmutableIntArray;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.descrycraft.descrycraft.camera.Photograph;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import static dev.descrycraft.descrycraft.client.ClientMenuProbe.*;

/** Feed a synthetic landscape into the same inspect entry point used by the copper camera item. */
final class CopperPlateProbe {
    private static final Component SAVE = Component.translatable("camera.descrycraft.plate.save");
    private static final Component SAVING = Component.translatable("camera.descrycraft.plate.saving");
    private static final Component SAVED = Component.translatable("camera.descrycraft.plate.saved");
    private static final Component ALBUM = Component.translatable("camera.descrycraft.plate.album");
    private static final Component PREVIOUS = Component.translatable("camera.descrycraft.plate.album.previous");
    private static final Component NEXT = Component.translatable("camera.descrycraft.plate.album.next");
    private static final Component GRID = Component.translatable("camera.descrycraft.plate.album.grid");
    private static final Component SELECT = Component.translatable("camera.descrycraft.plate.album.select");
    private final Minecraft minecraft;
    private final Path folder;
    private final Set<Path> existing = new HashSet<>();
    private int step;
    private NativeImage original;
    private int[] pixels;
    private int[] firstPixels;
    private CopperAlbumScreen covered;
    private CompletableFuture<Void> reload;
    private CopperCollageProbe collage;

    CopperPlateProbe(Minecraft mc) throws IOException {
        minecraft = mc;
        folder = mc.gameDirectory.toPath().resolve(PlateFiles.FOLDER);
        CameraScreen.inspect(Plate.NEW);
        if (Files.notExists(folder)) {
            step = -3;
            click(minecraft.gui.screen(), ALBUM);
        } else {
            preparePrints();
        }
    }

    private void preparePrints() throws IOException {
        // Six thumbnails plus at least one more page, even in a clean check directory.
        var now = LocalDateTime.now();
        for (int i = 2; i <= 6; i++) {
            try (var texture = PhotoPrint.develop(plate(landscape(i)).exposure(), true)) {
                PlateFiles.save(minecraft.gameDirectory.toPath(), PlateFiles.WIDTH, PlateFiles.HEIGHT,
                        texture.getPixels().getPixels(), now.minusSeconds(i));
            }
        }
        existing.addAll(prints());
    }

    boolean advance(Screen screen) throws IOException {
        switch (step) {
            case -3 -> {
                require(screen instanceof CopperAlbumScreen, "Missing empty album");
                String empty = Component.translatable("camera.descrycraft.plate.album.empty").getString();
                if (!screen.getNarrationMessage().getString().endsWith(empty)) return false;
                require(!widget(screen, PREVIOUS).active && !widget(screen, GRID).active && !widget(screen, NEXT).active,
                        "Empty album allowed navigation");
                require(!widget(screen, CopperDetailProbe.OPEN).active, "Can zoom an empty album");
                require(Files.notExists(folder), "Opening the album alone created a directory");
                capture(minecraft, "album-empty.png");
            }
            case -2 -> click(screen, CopperCollageProbe.LIBRARY);
            case -1 -> {
                String empty = Component.translatable("camera.descrycraft.collage.library.empty").getString();
                if (!screen.getNarrationMessage().getString().endsWith(empty)) return false;
                require(!widget(screen, PREVIOUS).active && !widget(screen, NEXT).active,
                        "Empty collage gallery allowed navigation");
                require(Files.notExists(folder), "Opening the empty gallery created a folder");
                click(screen, CommonComponents.GUI_BACK);
                click(minecraft.gui.screen(), CommonComponents.GUI_BACK);
                System.out.println("CLIENT-CHECK fresh empty album, saved collages and read-only access passed");
                preparePrints();
            }
            case 0 -> {
                require(screen instanceof CopperPlateScreen && !widget(screen, SAVE).active, "Blank plate is exportable");
                capture(minecraft, "plate-blank.png");
            }
            case 1 -> {
                CameraScreen.inspect(plate(ImmutableIntArray.of(7)));
                require(!widget(minecraft.gui.screen(), SAVE).active, "Incomplete plate is exportable");
                CameraScreen.inspect(plate(landscape()));
            }
            case 2 -> {
                original = texture();
                require(original.getWidth() == 384 && original.getHeight() == 240, "Wrong print size");
                pixels = original.getPixels();
                firstPixels = pixels;
                require(widget(screen, SAVE).active, "Cannot export a complete exposure");
                capture(minecraft, "plate-small.png");
            }
            case 3 -> {
                minecraft.options.guiScale().set(1);
                require(texture() == original && !original.isClosed(), "Resize recreated the print");
            }
            case 4 -> capture(minecraft, "plate-wide.png");
            case 5 -> {
                click(screen, SAVE);
                require(!widget(screen, SAVING).active, "Repeated save is still available");
            }
            case 6 -> {
                if (!screen.getNarrationMessage().getString().contains(".png")) return false;
                require(!widget(screen, SAVED).active, "Save was not acknowledged");
                require(verifyPrint(), "Saved file is missing");
                capture(minecraft, "plate-saved.png");
            }
            case 7 -> {
                click(screen, CommonComponents.GUI_DONE);
                require(original.isClosed(), "Texture was not released");
                minecraft.options.guiScale().set(2);
                CameraScreen.inspect(plate(landscape(1)));
                original = texture();
                pixels = original.getPixels();
                require(!Arrays.equals(firstPixels, pixels), "Test prints should be distinct");
                Screen next = minecraft.gui.screen();
                click(next, SAVE);
                click(next, CommonComponents.GUI_DONE);
                require(original.isClosed(), "Saving kept a native image alive after closing");
            }
            case 8 -> {
                if (!verifyPrint()) return false;
                System.out.println("CLIENT-CHECK copper prints passed including immediate close");
                CameraScreen.inspect(Plate.NEW);
                click(minecraft.gui.screen(), ALBUM);
            }
            case 9 -> {
                require(screen instanceof CopperAlbumScreen, "No album on a blank plate");
                if (!screen.getNarrationMessage().getString().endsWith(".png")) return false;
                require(!widget(screen, PREVIOUS).active, "Album did not start on its newest page");
                original = texture();
                require(Arrays.equals(pixels, original.getPixels()), "Newest page differs from exported image");
                capture(minecraft, "album-small.png");
            }
            case 10 -> {
                require(screen.keyPressed(new KeyEvent(InputConstants.KEY_PAGEDOWN, 0, 0)), "Page Down failed");
                require(original.isClosed(), "Page turn did not release old image");
            }
            case 11 -> {
                if (!screen.getNarrationMessage().getString().endsWith(".png")) return false;
                require(widget(screen, PREVIOUS).active, "Still on the first page after Page Down");
                require(Arrays.equals(firstPixels, texture().getPixels()), "Previous print does not match");
                require(screen.mouseScrolled(10, 10, 0, 1), "Wheel navigation failed");
            }
            case 12 -> {
                if (!screen.getNarrationMessage().getString().endsWith(".png")) return false;
                require(!widget(screen, PREVIOUS).active, "Wheel did not return to newest page");
                original = texture();
                click(screen, CommonComponents.GUI_BACK);
                require(original.isClosed(), "Closing the album did not release its texture");
                require(!widget(minecraft.gui.screen(), SAVE).active, "Album changed the held blank plate");
                click(minecraft.gui.screen(), CommonComponents.GUI_DONE);
            }
            case 13 -> {
                require(screen instanceof TitleScreen, "Album did not return to title");
                System.out.println("CLIENT-CHECK local album pixels, Page Down, wheel and return passed");
                click(screen, Component.translatable("menu.options"));
                Screen config = openHud(minecraft, minecraft.gui.screen());
                editBox(config).setValue("#bad2");
                click(config, ALBUM);
            }
            case 14 -> {
                require(screen instanceof CopperAlbumScreen && screen.isPauseScreen(), "No menu album");
                if (!screen.getNarrationMessage().getString().endsWith(".png")) return false;
                original = texture();
                require(Arrays.equals(pixels, original.getPixels()), "Settings did not show local prints");
                capture(minecraft, "album-from-settings.png");
            }
            case 15 -> {
                click(screen, GRID);
                require(original.isClosed(), "Grid kept the old single image");
                covered = (CopperAlbumScreen) screen;
                minecraft.gui.pushScreenLayer(new Screen(Component.literal("Test overlay")) {});
            }
            case 16 -> {
                require(screen != covered, "No test overlay");
                if (!sheetReady(covered)) return false;
                minecraft.gui.popScreenLayer();
                require(minecraft.gui.screen() == covered, "Closing the overlay did not restore the album");
                System.out.println("CLIENT-CHECK thumbnails completed underneath a temporary screen");
            }
            case 17 -> {
                require(thumbnails(screen).size() == 6 && !widget(screen, PREVIOUS).active && widget(screen, NEXT).active,
                        "Missing thumbnails or incorrect page bounds");
                require(!widget(screen, CopperDetailProbe.OPEN).active, "Can zoom a thumbnail sheet");
                original = texture();
                require(original.getWidth() == 576 && original.getHeight() == 240, "Unexpected contact sheet size");
                capture(minecraft, "album-thumbnails.png");
            }
            case 18 -> {
                if (reload == null) {
                    reload = minecraft.reloadResourcePacks();
                    return false;
                }
                if (!reload.isDone()) return false;
                reload.join();
                require(screen == covered && sheetReady(screen) && thumbnails(screen).size() == 6,
                        "Resource reload lost the open album");
                require(texture() == original && !original.isClosed(), "Resource reload lost the contact sheet");
                System.out.println("CLIENT-CHECK resource reload with open album passed");
                require(screen.keyPressed(new KeyEvent(InputConstants.KEY_END, 0, 0)), "End did not jump to last sheet");
                require(original.isClosed(), "Previous sheet was retained");
            }
            case 19 -> {
                if (!sheetReady(screen)) return false;
                require(!thumbnails(screen).isEmpty() && widget(screen, PREVIOUS).active && !widget(screen, NEXT).active,
                        "Invalid last sheet");
                require(screen.keyPressed(new KeyEvent(InputConstants.KEY_HOME, 0, 0)), "Home did not return to newest");
            }
            case 20 -> {
                if (!sheetReady(screen)) return false;
                require(!widget(screen, PREVIOUS).active, "Home did not show the first sheet");
                original = texture();
                click(screen, thumbnails(screen).get(1).getMessage());
                require(original.isClosed(), "Selecting a print retained the sheet");
            }
            case 21 -> {
                if (!screen.getNarrationMessage().getString().endsWith(".png")) return false;
                original = texture();
                require(Arrays.equals(firstPixels, original.getPixels()), "Wrong print from the second thumbnail");
                CopperDetailProbe.open(minecraft, screen);
                CopperDetailProbe.close(minecraft.gui.screen());
                require(minecraft.gui.screen() == screen && texture() == original && !original.isClosed(),
                        "Zoom closed the underlying print");
                System.out.println("CLIENT-CHECK six thumbnails, End, Home and pixel-exact selection passed");
                collage = new CopperCollageProbe(minecraft, screen);
            }
            case 22 -> {
                if (!collage.advance(screen)) return false;
            }
            case 23 -> {
                require(screen.width == 640 && texture() == original && !original.isClosed(), "Resize lost the album");
                screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 27, 0));
                require(original.isClosed(), "Settings album kept the print alive");
                var config = minecraft.gui.screen();
                require(config instanceof DescrycraftConfigScreen && config.width == 640
                        && editBox(config).getValue().equals("#bad2"), "Album lost the resized settings draft");
                click(config, CommonComponents.GUI_CANCEL);
                click(minecraft.gui.screen(), CommonComponents.GUI_DONE);
                minecraft.options.guiScale().set(2);
            }
            case 24 -> {
                require(screen instanceof TitleScreen && screen.width == 320, "Expected title before world check");
                System.out.println("CLIENT-CHECK album from settings, resize, Escape and draft retention passed");
                return true;
            }
            default -> throw new AssertionError("Unexpected plate check step");
        }
        step++;
        return false;
    }

    private static boolean sheetReady(Screen screen) {
        return screen.getNarrationMessage().getString().endsWith(SELECT.getString());
    }

    static List<AbstractWidget> thumbnails(Screen screen) {
        return screen.children().stream().filter(AbstractWidget.class::isInstance)
                .map(AbstractWidget.class::cast)
                .filter(w -> w.visible && w.getMessage().getString().startsWith("copper-")).toList();
    }

    private Set<Path> prints() throws IOException {
        if (!Files.isDirectory(folder)) return new HashSet<>();
        try (var files = Files.list(folder)) {
            return new HashSet<>(files.filter(path -> path.getFileName().toString().endsWith(".png")).toList());
        }
    }

    private boolean verifyPrint() throws IOException {
        Set<Path> added = prints();
        added.removeAll(existing);
        if (added.isEmpty()) return false;
        require(added.size() == 1, "A single click produced multiple files");
        Path path = added.iterator().next();
        byte[] data = Files.readAllBytes(path);
        // A save started just before closing the screen may still be writing the PNG.
        int n = data.length;
        if (n < 12 || data[n - 8] != 'I' || data[n - 7] != 'E' || data[n - 6] != 'N' || data[n - 5] != 'D') {
            return false;
        }
        try (var image = NativeImage.read(data)) {
            require(image.getWidth() == 384 && image.getHeight() == 240, "Wrong PNG dimensions");
            require(Arrays.equals(pixels, image.getPixels()), "PNG differs from the displayed print");
        }
        existing.add(path);
        System.out.println("CLIENT-CHECK verified " + path.getFileName() + " against all " + pixels.length + " pixels");
        return true;
    }

    private NativeImage texture() {
        String name = minecraft.gui.screen() instanceof CopperAlbumScreen ? "copper_album" : "copper_print";
        var texture = minecraft.getTextureManager().getTexture(DescrycraftClient.id(name));
        return ((DynamicTexture) texture).getPixels();
    }

    static Plate plate(ImmutableIntArray image) {
        return new Plate(0, new Photograph(0, List.of(), image, List.of()));
    }

    static ImmutableIntArray landscape() {
        return landscape(0);
    }

    private static ImmutableIntArray landscape(int variant) {
        int[] image = new int[Photograph.SIZE];
        for (int y = 0; y < Photograph.HEIGHT; y++) {
            for (int x = 0; x < Photograph.WIDTH; x++) {
                int light = 96 + 3 * y - variant * 13;
                int sun = 70 - variant * 7;
                int peak = 29 - variant * 3;
                if ((x - sun) * (x - sun) + (y - 16) * (y - 16) < 49) light = 250;
                if (y >= 12 + Math.abs(x - peak) * 2 / 3) light = x < peak ? 68 : 125;
                if (y >= 24 + Math.abs(x - 56) / 2) light = x < 56 ? 45 : 85;
                if (y >= 38) light = Math.abs(x - sun) < y / 6 ? 210 : 90 - (y - 38) * 2;
                if (y >= 38 && (y * 13 + x / 5) % 7 == 0) light += 32;
                if (y >= 50 + x / 5 || y >= 44 + (95 - x) / 3) light = 18;
                image[y * Photograph.WIDTH + ((variant & 1) == 1 ? Photograph.WIDTH - 1 - x : x)] = light;
            }
        }
        return ImmutableIntArray.copyOf(image);
    }
}
