package dev.descrycraft.descrycraft.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Local copper prints. Only a detached raster reaches the encoder, never the item or its data. */
final class PlateFiles {
    static final String FOLDER = "screenshots/descrycraft";
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("'copper-'uuuuMMdd-HHmmss", Locale.ROOT);

    private PlateFiles() {}

    static Path save(Path game, int width, int height, int[] argb, LocalDateTime time) throws IOException {
        if (width <= 0 || height <= 0 || argb.length != (long) width * height) {
            throw new IllegalArgumentException("Incomplete copper print");
        }
        Path folder = Files.createDirectories(game.resolve(FOLDER));
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, argb, 0, width);
        // Finish encoding before creating a file. Do not change ImageIO's global cache settings.
        var buffer = new ByteArrayOutputStream();
        try (var stream = new MemoryCacheImageOutputStream(buffer)) {
            if (!ImageIO.write(image, "png", stream)) throw new IOException("Missing PNG encoder");
        }
        byte[] bytes = buffer.toByteArray();
        String stem = NAME.format(time);
        for (int index = 0; ; index++) {
            Path file = folder.resolve(stem + (index == 0 ? "" : "-" + index) + ".png");
            try {
                return Files.write(file, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } catch (FileAlreadyExistsException ignored) {
                // A second print from this second, or a previous session. Never overwrite it.
            }
        }
    }
}
