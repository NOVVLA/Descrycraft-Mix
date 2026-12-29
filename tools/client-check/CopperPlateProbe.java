package dev.descrycraft.descrycraft.client;

import com.google.common.primitives.ImmutableIntArray;
import com.mojang.blaze3d.platform.NativeImage;
import dev.descrycraft.descrycraft.camera.Photograph;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import static dev.descrycraft.descrycraft.client.ClientMenuProbe.*;

/** Feed a synthetic landscape into the same inspect entry point used by the copper camera item. */
final class CopperPlateProbe {
    private static final Component SAVE = Component.translatable("camera.descrycraft.plate.save");
    private static final Component SAVING = Component.translatable("camera.descrycraft.plate.saving");
    private static final Component SAVED = Component.translatable("camera.descrycraft.plate.saved");
    private final Minecraft minecraft;
    private final Path folder;
    private final Set<Path> existing;
    private int step;
    private NativeImage original;
    private int[] pixels;

    CopperPlateProbe(Minecraft mc) throws IOException {
        minecraft = mc;
        folder = mc.gameDirectory.toPath().resolve(PlateFiles.FOLDER);
        existing = prints();
        CameraScreen.inspect(Plate.NEW);
    }

    boolean advance(Screen screen) throws IOException {
        switch (step) {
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
                CameraScreen.inspect(plate(landscape()));
                original = texture();
                Screen next = minecraft.gui.screen();
                click(next, SAVE);
                click(next, CommonComponents.GUI_DONE);
                require(original.isClosed(), "Saving kept a native image alive after closing");
            }
            case 8 -> {
                if (!verifyPrint()) return false;
                System.out.println("CLIENT-CHECK copper prints passed including immediate close");
                return true;
            }
            default -> throw new AssertionError("Unexpected plate check step");
        }
        step++;
        return false;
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
        var texture = minecraft.getTextureManager().getTexture(DescrycraftClient.id("copper_print"));
        return ((DynamicTexture) texture).getPixels();
    }

    private static Plate plate(ImmutableIntArray image) {
        return new Plate(0, new Photograph(0, List.of(), image, List.of()));
    }

    private static ImmutableIntArray landscape() {
        int[] image = new int[Photograph.SIZE];
        for (int y = 0; y < Photograph.HEIGHT; y++) {
            for (int x = 0; x < Photograph.WIDTH; x++) {
                int light = 96 + 3 * y;
                if ((x - 70) * (x - 70) + (y - 16) * (y - 16) < 49) light = 250;
                if (y >= 12 + Math.abs(x - 29) * 2 / 3) light = x < 29 ? 68 : 125;
                if (y >= 24 + Math.abs(x - 56) / 2) light = x < 56 ? 45 : 85;
                if (y >= 38) light = Math.abs(x - 70) < y / 6 ? 210 : 90 - (y - 38) * 2;
                if (y >= 38 && (y * 13 + x / 5) % 7 == 0) light += 32;
                if (y >= 50 + x / 5 || y >= 44 + (95 - x) / 3) light = 18;
                image[y * Photograph.WIDTH + x] = light;
            }
        }
        return ImmutableIntArray.copyOf(image);
    }
}
