package dev.descrycraft.descrycraft.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Local copper prints. Only a detached raster reaches the encoder, never the item or its data. */
final class PlateFiles {
    static final String FOLDER = "screenshots/descrycraft";
    static final int WIDTH = 384, HEIGHT = 240;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss", Locale.ROOT);
    private static final Pattern FILE = Pattern.compile("copper-[0-9]{8}-[0-9]{6}(?:-[1-9][0-9]{0,9})?\\.png");
    private static final int STAMP_LENGTH = "copper-00000000-000000".length();
    private static final int MAX_BYTES = 1024 * 1024;

    private PlateFiles() {}

    static Path save(Path game, int width, int height, int[] argb, LocalDateTime time) throws IOException {
        return writePng(game, width, height, argb, "copper-" + STAMP.format(time));
    }

    static Path saveCollage(Path game, CopperCollage collage, LocalDateTime time) throws IOException {
        // Collages and original prints share a folder, but only originals are album pages.
        return writePng(game, collage.width(), collage.height(), collage.pixels(), "collage-" + STAMP.format(time));
    }

    private static Path writePng(Path game, int width, int height, int[] argb, String stem) throws IOException {
        if (width <= 0 || height <= 0 || argb.length != (long) width * height) {
            throw new IllegalArgumentException("Incomplete copper print");
        }
        Path folder = Files.createDirectories(game.resolve(FOLDER));
        requireAlbum(folder);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, argb, 0, width);
        // Finish encoding before creating a file. Do not change ImageIO's global cache settings.
        var buffer = new ByteArrayOutputStream();
        try (var stream = new MemoryCacheImageOutputStream(buffer)) {
            if (!ImageIO.write(image, "png", stream)) throw new IOException("Missing PNG encoder");
        }
        byte[] bytes = buffer.toByteArray();
        for (int index = 0; ; index++) {
            Path file = folder.resolve(stem + (index == 0 ? "" : "-" + index) + ".png");
            try {
                return Files.write(file, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } catch (FileAlreadyExistsException ignored) {
                // Another export used this name. Never overwrite it.
            }
        }
    }

    /** Only our own filename convention, newest first. Sort same-second copies numerically. */
    static List<Path> list(Path game) throws IOException {
        Path folder = game.resolve(FOLDER);
        if (Files.notExists(folder, LinkOption.NOFOLLOW_LINKS)) return List.of();
        requireAlbum(folder);
        var order = Comparator.comparing((Path path) -> path.getFileName().toString().substring(0, STAMP_LENGTH))
                .thenComparingInt(path -> path.getFileName().toString().length())
                .thenComparing(path -> path.getFileName().toString());
        try (var files = Files.list(folder)) {
            return files.filter(PlateFiles::isPrint).sorted(order.reversed()).toList();
        }
    }

    private static void requireAlbum(Path folder) throws IOException {
        // createDirectories follows a directory link, and a listed folder can also be
        // replaced between listing a page and opening it. Apply the same rule throughout.
        if (folder == null || !Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Not an album folder");
        }
    }

    private static boolean isPrint(Path path) {
        return FILE.matcher(path.getFileName().toString()).matches()
                && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS);
    }

    /** Read one saved PNG off-thread. Reject oversized or replaced files before allocating pixels. */
    static int[] load(Path path) throws IOException {
        return decode(path, 1);
    }

    static int[] thumbnail(Path path) throws IOException {
        return decode(path, 2);
    }

    private static int[] decode(Path path, int sample) throws IOException {
        requireAlbum(path.getParent());
        if (!isPrint(path)) throw new IOException("Missing or invalid copper print");
        byte[] bytes;
        try (var file = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            bytes = file.readNBytes(MAX_BYTES + 1);
        }
        if (bytes.length > MAX_BYTES) throw new IOException("Oversized copper print");
        var reader = ImageIO.getImageReadersByFormatName("png").next();
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            reader.setInput(input, true, true);
            if (reader.getWidth(0) != WIDTH || reader.getHeight(0) != HEIGHT) {
                throw new IOException("Unexpected copper print dimensions");
            }
            var params = reader.getDefaultReadParam();
            params.setSourceSubsampling(sample, sample, 0, 0);
            int width = WIDTH / sample;
            return reader.read(0, params).getRGB(0, 0, width, HEIGHT / sample, null, 0, width);
        } finally {
            reader.dispose();
        }
    }
}
