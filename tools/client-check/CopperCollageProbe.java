package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputQuirks;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import static dev.descrycraft.descrycraft.client.ClientMenuProbe.*;
import static dev.descrycraft.descrycraft.client.CopperPlateProbe.thumbnails;

/** Select prints on two sheets and compare the exported PNG with both the originals and the preview. */
final class CopperCollageProbe {
    static final Component LIBRARY = Component.translatable("camera.descrycraft.collage.library");
    private static final Component PREVIEW = Component.translatable("camera.descrycraft.collage.preview");
    private static final Component CLEAR = Component.translatable("camera.descrycraft.collage.clear");
    private static final Component NEXT = Component.translatable("camera.descrycraft.plate.album.next");
    private static final Component SAVE = Component.translatable("camera.descrycraft.plate.save");
    private static final Component UNDO = Component.translatable("camera.descrycraft.collage.undo");
    private static final Component REDO = Component.translatable("camera.descrycraft.collage.redo");
    private final Minecraft mc;
    private final Screen album;
    private final Path game;
    private final List<Path> originals;
    private final List<Path> before;
    private NativeImage image;
    private int[] exported;
    private CopperCollage expected;
    private CopperFrame frame = CopperFrame.COPPER;
    private int frameChanges;
    private Path firstVariant;
    private byte[] firstBytes;
    private Path newest;
    private Path rearranged;
    private int[] swapped;
    private int reorderStep;
    private CopperLayoutProbe layouts;
    private int step;

    CopperCollageProbe(Minecraft mc, Screen album) throws IOException {
        this.mc = mc;
        this.album = album;
        game = mc.gameDirectory.toPath();
        originals = PlateFiles.list(game);
        if (PlateFiles.listCollages(game).isEmpty()) {
            PlateFiles.saveCollage(game, CopperCollage.compose(originals.subList(0, 2)), LocalDateTime.now().minusDays(1));
        }
        before = collages();
        click(album, Component.translatable("camera.descrycraft.collage.create"));
    }

    boolean advance(Screen screen) throws IOException {
        switch (step) {
            case 0 -> {
                require(screen instanceof CopperAlbumScreen && screen != album, "Missing picker");
                if (thumbnails(screen).isEmpty()) return false;
                require(!widget(screen, PREVIEW).active, "Empty selection can be saved");
                pick(screen, 1);
                require(!widget(screen, PREVIEW).active, "One image can be saved as a collage");
                pick(screen, 0);
                require(widget(screen, PREVIEW).active, "Two selections cannot be opened");
                pick(screen, 1);
                require(!widget(screen, PREVIEW).active, "Failed to deselect");
                click(screen, CLEAR);
                for (int i = 0; i < CopperCollage.MAX; i++) pick(screen, i);
                require(thumbnails(screen).stream().allMatch(tile -> tile.active),
                        "A full selection must still allow deselection");
                click(screen, NEXT);
            }
            case 1 -> {
                if (thumbnails(screen).isEmpty()) return false;
                require(widget(screen, PREVIEW).active && thumbnails(screen).stream().noneMatch(tile -> tile.active),
                        "The seventh print was selectable");
                click(screen, CLEAR);
                require(!widget(screen, PREVIEW).active && !widget(screen, CLEAR).active
                                && thumbnails(screen).getFirst().active,
                        "Clearing the selection did not restore available prints");
                System.out.println("CLIENT-CHECK six-print limit, cross-page clear and reselect passed");
                click(screen, Component.translatable("camera.descrycraft.plate.album.previous"));
            }
            case 2 -> {
                if (thumbnails(screen).isEmpty()) return false;
                pick(screen, 1);
                pick(screen, 0);
            }
            case 3 -> capture(mc, "collage-picks.png");
            case 4 -> click(screen, NEXT);
            case 5 -> {
                if (thumbnails(screen).isEmpty()) return false;
                require(widget(screen, PREVIEW).active, "Page turn lost the selection");
                pick(screen, 0);
                click(screen, PREVIEW);
                var loading = mc.gui.screen();
                require(loading instanceof CopperCollageScreen && !widget(loading, SAVE).active, "Invalid loading state");
                require(!widget(loading, frameLabel()).active, "Can change frame while loading");
                click(loading, CommonComponents.GUI_BACK);
                require(mc.gui.screen() == screen, "Closing a preview did not restore the selection");
                click(screen, PREVIEW);
            }
            case 6 -> {
                require(screen instanceof CopperCollageScreen && screen.isPauseScreen(), "Expected a paused preview");
                var preview = (CopperCollageScreen) screen;
                if (preview.print == null) return false;
                image = preview.print.getPixels();
                expected = CopperCollage.compose(List.of(originals.get(1), originals.get(0), originals.get(6)));
                require(Arrays.equals(expected.pixels(), image.getPixels()), "Mixed up picks across pages");
                capture(mc, "collage-preview.png");
            }
            case 7 -> {
                if (frameChanges == 1 || frameChanges == 2 || frameChanges == 3) {
                    capture(mc, "frame-" + frame.key + ".png");
                }
                if (frameChanges < 6) {
                    changeFrame(screen);
                    frameChanges++;
                    return false;
                }
                require(frame == CopperFrame.NIGHT, "Unexpected frame cycle");
                mc.options.guiScale().set(1);
            }
            case 8 -> {
                require(screen.width == 640 && !image.isClosed() && widget(screen, frameLabel()).active
                        && Arrays.equals(image.getPixels(), expected.pixels()), "Resize lost the selected frame");
                capture(mc, "collage-wide.png");
            }
            case 9 -> {
                if (!reorder(screen)) return false;
                click(screen, SAVE);
                require(!widget(screen, Component.translatable("camera.descrycraft.plate.saving")).active
                        && !widget(screen, frameLabel()).active, "Can edit or repeat an export in progress");
            }
            case 10 -> {
                if (!screen.getNarrationMessage().getString().endsWith(".png")) return false;
                var added = collages().stream().filter(path -> !before.contains(path) && !path.equals(rearranged)).toList();
                require(added.size() == (firstVariant == null ? 1 : 2), "An export must create one new PNG");
                newest = added.stream().filter(path -> !path.equals(firstVariant)).findFirst().orElseThrow();
                exported = image.getPixels();
                try (var decoded = NativeImage.read(Files.readAllBytes(newest))) {
                    require(image.getWidth() == decoded.getWidth() && image.getHeight() == decoded.getHeight()
                            && Arrays.equals(exported, decoded.getPixels()), "Saved collage differs from preview");
                    System.out.println("CLIENT-CHECK cross-page collage verified " + decoded.getWidth() + "x"
                            + decoded.getHeight() + " " + frame.key + " " + newest.getFileName());
                }
                if (firstVariant == null) {
                    firstVariant = newest;
                    firstBytes = Files.readAllBytes(newest);
                    changeFrame(screen);
                    require(widget(screen, SAVE).active, "Cannot save a second style");
                    click(screen, SAVE);
                    return false;
                }
                require(Arrays.equals(firstBytes, Files.readAllBytes(firstVariant)), "Second style replaced the first");
                require(Arrays.equals(PlateFiles.loadCollage(rearranged).pixels(), swapped), "Swapped export changed");
                System.out.println("CLIENT-CHECK four frames on the same texture and two independent PNGs passed");
                require(originals.equals(PlateFiles.list(game)), "Collage replaced an album entry");
                click(screen, CommonComponents.GUI_BACK);
                require(image.isClosed(), "Closing the preview leaked a texture");
            }
            case 11 -> {
                require(widget(screen, PREVIEW).active, "Lost picks after export");
                click(screen, CommonComponents.GUI_CANCEL);
                require(mc.gui.screen() == album, "Closing picker lost the initial album");
                click(album, LIBRARY);
                click(mc.gui.screen(), CommonComponents.GUI_BACK);
                require(mc.gui.screen() == album, "Closing a pending gallery read lost the album");
                click(album, LIBRARY);
            }
            case 12 -> {
                require(screen instanceof CopperAlbumScreen && screen != album && screen.isPauseScreen(),
                        "Missing saved collage gallery");
                var gallery = (CopperAlbumScreen) screen;
                if (gallery.print == null) return false;
                image = gallery.print.getPixels();
                require(screen.getNarrationMessage().getString().endsWith(newest.getFileName().toString())
                        && Arrays.equals(exported, image.getPixels()), "Newest saved collage did not round-trip");
                require(widget(screen, NEXT).active && thumbnails(screen).isEmpty(), "Incorrect gallery controls");
                mc.options.guiScale().set(2);
            }
            case 13 -> {
                require(screen.width == 320 && !image.isClosed(), "Resize lost the saved collage");
                capture(mc, "collage-gallery.png");
            }
            case 14 -> CopperDetailProbe.open(mc, screen);
            case 15 -> capture(mc, "collage-detail.png");
            case 16 -> mc.options.guiScale().set(1);
            case 17 -> {
                require(screen.width == 640, "Resize in zoom failed");
                CopperDetailProbe.close(screen);
                var gallery = (CopperAlbumScreen) mc.gui.screen();
                require(gallery.print.getPixels() == image && !image.isClosed(), "Zoom replaced the gallery texture");
                System.out.println("CLIENT-CHECK zoom, fit, wheel, drag, keys, resize and shared texture passed");
                click(gallery, NEXT);
                require(image.isClosed(), "Turning gallery pages leaked a texture");
            }
            case 18 -> {
                var page = (CopperAlbumScreen) screen;
                if (page.print == null) return false;
                var older = PlateFiles.listCollages(game).get(1);
                try (var decoded = NativeImage.read(Files.readAllBytes(older))) {
                    require(Arrays.equals(page.print.getPixels().getPixels(), decoded.getPixels()),
                            "Previous collage differs from its PNG");
                    System.out.println("CLIENT-CHECK older collage verified " + older.getFileName());
                }
                require(screen.mouseScrolled(0, 0, 0, 1), "Gallery wheel did not return to the newest page");
            }
            case 19 -> {
                var page = (CopperAlbumScreen) screen;
                if (page.print == null) return false;
                image = page.print.getPixels();
                require(Arrays.equals(image.getPixels(), exported), "Wrong collage after turning pages");
                click(screen, CommonComponents.GUI_BACK);
                require(image.isClosed() && mc.gui.screen() == album, "Gallery did not close cleanly");
                require(originals.equals(PlateFiles.list(game)), "Gallery modified the original prints");
                System.out.println("CLIENT-CHECK saved gallery pixels, resize, turn, wheel, early close and return passed");
                layouts = new CopperLayoutProbe(mc, album, originals);
            }
            case 20 -> { return layouts.advance(screen); }
            default -> throw new AssertionError("Unexpected collage step");
        }
        step++;
        return false;
    }

    private List<Path> collages() throws IOException {
        try (var files = Files.list(game.resolve(PlateFiles.FOLDER))) {
            return files.filter(path -> path.getFileName().toString().startsWith("collage-")).toList();
        }
    }

    private boolean reorder(Screen screen) throws IOException {
        Component first = Component.translatable("camera.descrycraft.collage.panel", 1, 3);
        Component cancel = Component.translatable("camera.descrycraft.collage.cancel", 1);
        Component target = Component.translatable("camera.descrycraft.collage.target", 1, 3);
        Component saved = Component.translatable("camera.descrycraft.plate.saved");
        switch (reorderStep) {
            case 0 -> {
                require(!widget(screen, UNDO).active && !widget(screen, REDO).active, "History started nonempty");
                click(screen, first);
                require(!widget(screen, SAVE).active && !widget(screen, frameLabel()).active, "Unfinished edit is saveable");
                click(screen, cancel);
                require(widget(screen, SAVE).active && Arrays.equals(image.getPixels(), expected.pixels()), "Cancel changed the print");
                click(screen, first);
                mc.options.guiScale().set(2);
            }
            case 1 -> {
                require(screen.width == 320 && widget(screen, cancel).active && !widget(screen, SAVE).active,
                        "Lost first panel during resize");
                capture(mc, "collage-swap.png");
            }
            case 2 -> {
                var button = widget(screen, target);
                mc.setLastInputType(InputType.KEYBOARD_TAB);
                for (int tab = 0; tab < 8 && screen.getFocused() != button; tab++) {
                    screen.keyPressed(new KeyEvent(InputConstants.KEY_TAB, '\t', 0));
                }
                require(screen.getFocused() == button, "Cannot tab to the small panel");
                screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 13, 0));
                swapped = CopperCollage.compose(List.of(originals.get(6), originals.get(0), originals.get(1)), frame).pixels();
                require(!Arrays.equals(swapped, expected.pixels()), "Swap fixtures must be visibly different");
                require(((CopperCollageScreen) screen).print.getPixels() == image
                        && Arrays.equals(image.getPixels(), swapped), "Keyboard swap changed the texture or pixels");
            }
            case 3 -> capture(mc, "collage-swapped.png");
            case 4 -> {
                click(screen, CommonComponents.GUI_BACK);
                var picker = mc.gui.screen();
                require(image.isClosed() && thumbnails(picker).getFirst().getMessage().getString()
                        .endsWith(Component.translatable("camera.descrycraft.collage.order", 1).getString()),
                        "Page two did not show the new position");
                click(picker, PREVIEW);
            }
            case 5 -> {
                var preview = (CopperCollageScreen) screen;
                if (preview.print == null) return false;
                image = preview.print.getPixels();
                require(widget(screen, frameLabel()).active && Arrays.equals(image.getPixels(), swapped),
                        "Reopening lost the selected frame or order");
                checkHistory(screen, first, cancel);
                capture(mc, "collage-redo.png");
            }
            case 6 -> {
                click(screen, SAVE);
                require(!widget(screen, first).active, "Can swap during save");
                require(!widget(screen, UNDO).active && !widget(screen, REDO).active, "History active during save");
            }
            case 7 -> {
                if (!screen.getNarrationMessage().getString().endsWith(".png")) return false;
                var added = collages().stream().filter(path -> !before.contains(path)).toList();
                require(added.size() == 1, "Expected one reordered export");
                rearranged = added.getFirst();
                try (var decoded = NativeImage.read(Files.readAllBytes(rearranged))) {
                    require(Arrays.equals(swapped, decoded.getPixels()), "Wrong order or GUI marks in reordered PNG");
                }
                click(screen, first);
                click(screen, cancel);
                require(!widget(screen, saved).active && screen.getNarrationMessage().getString()
                        .endsWith(rearranged.getFileName().toString()), "Cancel lost save confirmation");
                click(screen, first);
                click(screen, target);
                require(widget(screen, SAVE).active && Arrays.equals(image.getPixels(), expected.pixels()),
                        "Mouse swap after saving did not restore original pixels");
                click(screen, UNDO);
                require(widget(screen, REDO).active && Arrays.equals(image.getPixels(), swapped),
                        "Post-save undo did not restore the previous arrangement");
                click(screen, first);
                click(screen, target);
                require(!widget(screen, REDO).active && Arrays.equals(image.getPixels(), expected.pixels()),
                        "A new swap did not discard redo");
                mc.options.guiScale().set(1);
            }
            case 8 -> {
                require(screen.width == 640 && widget(screen, SAVE).active, "Restored print lost on resize");
                System.out.println("CLIENT-CHECK mouse and keyboard swaps, resize, cancel, picker order, retained frame and PNG passed "
                        + rearranged.getFileName());
                return true;
            }
            default -> throw new AssertionError("Unexpected reorder step");
        }
        reorderStep++;
        return false;
    }

    private void checkHistory(Screen screen, Component first, Component cancel) {
        int edit = InputQuirks.EDIT_SHORTCUT_KEY_MODIFIER;
        var undo = new KeyEvent(InputConstants.KEY_Z, 0, edit);
        var redo = new KeyEvent(InputConstants.KEY_Y, 0, edit);
        var shifted = new KeyEvent(InputConstants.KEY_Z, 0, edit | InputConstants.MOD_SHIFT);
        require(widget(screen, UNDO).active && !widget(screen, REDO).active, "Lost history after returning to picker");
        click(screen, first);
        require(!widget(screen, UNDO).active && !screen.keyPressed(undo), "Undo interrupted an unfinished swap");
        click(screen, cancel);
        click(screen, UNDO);
        require(!widget(screen, UNDO).active && widget(screen, REDO).active
                && Arrays.equals(image.getPixels(), expected.pixels()), "Mouse undo did not restore original");
        click(screen, REDO);
        require(Arrays.equals(image.getPixels(), swapped), "Mouse redo failed");
        for (var replay : List.of(redo, shifted)) {
            require(screen.keyPressed(undo) && Arrays.equals(image.getPixels(), expected.pixels()), "Shortcut undo failed");
            require(screen.keyPressed(replay) && Arrays.equals(image.getPixels(), swapped), "Shortcut redo failed");
        }
        require(((CopperCollageScreen) screen).print.getPixels() == image && widget(screen, frameLabel()).active,
                "History changed the preview texture or frame");
        System.out.println("CLIENT-CHECK undo/redo buttons, keyboard shortcuts, retained history and unchanged frame passed");
    }

    private Component frameLabel() {
        return Component.translatable("camera.descrycraft.frame." + frame.key);
    }

    private void changeFrame(Screen screen) {
        click(screen, frameLabel());
        frame = frame.next();
        frame.paint(expected::fill, expected.width(), expected.height(), CopperCollage.layout(3));
        require(widget(screen, frameLabel()).active, "Missing frame name " + frame);
        require(((CopperCollageScreen) screen).print.getPixels() == image, "Switch replaced the native image");
        require(Arrays.equals(expected.pixels(), image.getPixels()), "Wrong preview pixels for " + frame);
    }

    private static void pick(Screen screen, int slot) {
        click(screen, thumbnails(screen).get(slot).getMessage());
    }
}
