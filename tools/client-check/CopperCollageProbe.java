package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
    private int step;

    CopperCollageProbe(Minecraft mc, Screen album) throws IOException {
        this.mc = mc;
        this.album = album;
        game = mc.gameDirectory.toPath();
        originals = PlateFiles.list(game);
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
                try (var decoded = NativeImage.read(Files.readAllBytes(added.getFirst()))) {
                    require(image.getWidth() == decoded.getWidth() && image.getHeight() == decoded.getHeight()
                            && Arrays.equals(image.getPixels(), decoded.getPixels()), "Saved collage differs from preview");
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
