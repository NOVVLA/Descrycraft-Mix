package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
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
    private final Minecraft mc;
    private final Screen album;
    private final Path game;
    private final List<Path> originals;
    private final List<Path> before;
    private NativeImage image;
    private int[] exported;
    private Path newest;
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
                click(loading, CommonComponents.GUI_BACK);
                require(mc.gui.screen() == screen, "Closing a preview did not restore the selection");
                click(screen, PREVIEW);
            }
            case 6 -> {
                require(screen instanceof CopperCollageScreen && screen.isPauseScreen(), "Expected a paused preview");
                var preview = (CopperCollageScreen) screen;
                if (preview.print == null) return false;
                image = preview.print.getPixels();
                var expected = CopperCollage.compose(List.of(originals.get(1), originals.get(0), originals.get(6)));
                require(Arrays.equals(expected.pixels(), image.getPixels()), "Mixed up picks across pages");
                capture(mc, "collage-preview.png");
            }
            case 7 -> mc.options.guiScale().set(1);
            case 8 -> {
                require(screen.width == 640 && !image.isClosed(), "Resize lost the collage");
                capture(mc, "collage-wide.png");
            }
            case 9 -> {
                click(screen, SAVE);
                require(!widget(screen, Component.translatable("camera.descrycraft.plate.saving")).active,
                        "Repeated export was not blocked");
            }
            case 10 -> {
                if (!screen.getNarrationMessage().getString().endsWith(".png")) return false;
                var added = collages().stream().filter(path -> !before.contains(path)).toList();
                require(added.size() == 1, "A collage export must create one PNG");
                newest = added.getFirst();
                exported = image.getPixels();
                try (var decoded = NativeImage.read(Files.readAllBytes(newest))) {
                    require(image.getWidth() == decoded.getWidth() && image.getHeight() == decoded.getHeight()
                            && Arrays.equals(exported, decoded.getPixels()), "Saved collage differs from preview");
                    System.out.println("CLIENT-CHECK cross-page collage verified " + decoded.getWidth() + "x"
                            + decoded.getHeight() + " " + added.getFirst().getFileName());
                }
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
                return true;
            }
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

    private static void pick(Screen screen, int slot) {
        click(screen, thumbnails(screen).get(slot).getMessage());
    }
}
