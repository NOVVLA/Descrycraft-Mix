package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import static dev.descrycraft.descrycraft.client.ClientMenuProbe.*;
import static dev.descrycraft.descrycraft.client.CopperPlateProbe.thumbnails;

/** Click the real panel buttons for every layout at both supported test scales. */
final class CopperLayoutProbe {
    private static final Component UNDO = label("undo");
    private static final Component REDO = label("redo");
    private final Minecraft mc;
    private final Screen album;
    private final List<Path> photos;
    private int count = CopperCollage.MIN;
    private int stage;
    private int first;
    private int next = 1;
    private int swaps;
    private int[] original;
    private NativeImage image;

    CopperLayoutProbe(Minecraft mc, Screen album, List<Path> photos) {
        this.mc = mc;
        this.album = album;
        this.photos = photos;
        click(album, label("create"));
    }

    boolean advance(Screen screen) throws IOException {
        switch (stage) {
            case 0 -> {
                var tiles = thumbnails(screen);
                if (tiles.isEmpty()) return false;
                require(tiles.size() == CopperCollage.MAX, "Expected first page of prints");
                if (count == CopperCollage.MIN) click(screen, tiles.getFirst());
                click(screen, tiles.get(count - 1));
                click(screen, label("preview"));
            }
            case 1 -> {
                var preview = (CopperCollageScreen) screen;
                if (preview.print == null) return false;
                image = preview.print.getPixels();
                original = CopperCollage.compose(photos.subList(0, count)).pixels();
                require(Arrays.equals(original, image.getPixels()), "Wrong pick order for layout " + count);
                require(!widget(screen, UNDO).active && !widget(screen, REDO).active, "Adding a print kept old history");
                mc.options.guiScale().set(2);
            }
            case 2, 4 -> {
                int width = stage == 2 ? 320 : 640;
                require(screen.width == width && !image.isClosed(), "Lost layout on resize");
                if (first == 0 && next == 1) capture(mc, "layout-" + count + "-" + width + ".png");
                exercisePair(screen);
                if (++next < count) return false;
                if (++first < count - 1) {
                    next = first + 1;
                    return false;
                }
                System.out.println("CLIENT-CHECK " + count + " prints at " + width + "px: "
                        + count * (count - 1) / 2 + " pairs, swaps and undo passed");
                first = 0;
                next = 1;
            }
            case 3 -> mc.options.guiScale().set(1);
            case 5 -> {
                click(screen, CommonComponents.GUI_BACK);
                require(image.isClosed(), "Layout preview retained a native image");
                if (++count <= CopperCollage.MAX) {
                    stage = 0;
                    return false;
                }
            }
            case 6 -> {
                click(screen, CommonComponents.GUI_CANCEL);
                require(mc.gui.screen() == album && album.width == 640 && swaps == 70, "Missing layout coverage or album");
                require(photos.equals(PlateFiles.list(mc.gameDirectory.toPath())), "Layouts changed album entries");
                System.out.println("CLIENT-CHECK all 70 panel pairs, picker history invalidation and clean return passed");
                return true;
            }
            default -> throw new AssertionError("Unexpected layout check stage");
        }
        stage++;
        return false;
    }

    private void exercisePair(Screen screen) throws IOException {
        var order = new ArrayList<>(photos.subList(0, count));
        Collections.swap(order, first, next);
        var expected = CopperCollage.compose(order).pixels();
        click(screen, label("panel", first + 1, count));
        click(screen, label("target", first + 1, next + 1));
        require(((CopperCollageScreen) screen).print.getPixels() == image, "Swap replaced native image");
        require(Arrays.equals(image.getPixels(), expected), "Swapped preview differs from a fresh composition");
        click(screen, UNDO);
        require(Arrays.equals(image.getPixels(), original), "Undo lost pixels");
        require(widget(screen, REDO).active && !widget(screen, UNDO).active, "Unexpected history after undo");
        swaps++;
    }

    private static Component label(String key, Object... values) {
        return Component.translatable("camera.descrycraft.collage." + key, values);
    }
}
