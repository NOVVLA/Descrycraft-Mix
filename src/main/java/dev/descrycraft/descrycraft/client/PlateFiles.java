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

    private enum Kind {
        PRINT("copper-", 1024 * 1024),
        COLLAGE("collage-", 4 * 1024 * 1024);

        final String prefix;
        final Pattern pattern;
        final int maxBytes;

        Kind(String prefix, int maxBytes) {
            this.prefix = prefix;
            this.pattern = Pattern.compile(prefix + "[0-9]{8}-[0-9]{6}(?:-[1-9][0-9]{0,9})?\\.png");
            this.maxBytes = maxBytes;
        }

        boolean matches(Path path) {
            return pattern.matcher(path.getFileName().toString()).matches()
                    && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS);
        }

        boolean supports(int width, int height) {
            return this == PRINT ? width == WIDTH && height == HEIGHT : CopperCollage.supports(width, height);
        }
    }

    private PlateFiles() {}

    static Path save(Path game, int width, int height, int[] argb, LocalDateTime time) throws IOException {
        return writePng(game, width, height, argb, Kind.PRINT.prefix + STAMP.format(time));
    }

    static Path saveCollage(Path game, CopperCollage collage, LocalDateTime time) throws IOException {
        return writePng(game, collage.width(), collage.height(), collage.pixels(), Kind.COLLAGE.prefix + STAMP.format(time));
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
        return list(game, Kind.PRINT);
    }

    static List<Path> listCollages(Path game) throws IOException {
        return list(game, Kind.COLLAGE);
    }

    private static List<Path> list(Path game, Kind kind) throws IOException {
        Path folder = game.resolve(FOLDER);
        if (Files.notExists(folder, LinkOption.NOFOLLOW_LINKS)) return List.of();
        requireAlbum(folder);
        int stemLength = kind.prefix.length() + "00000000-000000".length();
        var order = Comparator.comparing((Path path) -> path.getFileName().toString().substring(0, stemLength))
                .thenComparingInt(path -> path.getFileName().toString().length())
                .thenComparing(path -> path.getFileName().toString());
        try (var files = Files.list(folder)) {
            return files.filter(kind::matches).sorted(order.reversed()).toList();
        }
    }

    private static void requireAlbum(Path folder) throws IOException {
        // createDirectories follows a directory link, and a listed folder can also be
        // replaced between listing a page and opening it. Apply the same rule throughout.
        if (folder == null || !Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Not an album folder");
        }
    }

    /** Read one saved PNG off-thread. Reject oversized or replaced files before allocating pixels. */
    static int[] load(Path path) throws IOException {
        return pixels(decode(path, Kind.PRINT, 1));
    }

    static int[] thumbnail(Path path) throws IOException {
        return pixels(decode(path, Kind.PRINT, 2));
    }

    static CopperCollage loadCollage(Path path) throws IOException {
        BufferedImage image = decode(path, Kind.COLLAGE, 1);
        return new CopperCollage(image.getWidth(), image.getHeight(), pixels(image));
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private static BufferedImage decode(Path path, Kind kind, int sample) throws IOException {
        requireAlbum(path.getParent());
        if (!kind.matches(path)) throw new IOException("Missing or invalid copper print");
        byte[] bytes;
        try (var file = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            bytes = file.readNBytes(kind.maxBytes + 1);
        }
        if (bytes.length > kind.maxBytes) throw new IOException("Oversized copper print");
        var reader = ImageIO.getImageReadersByFormatName("png").next();
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            reader.setInput(input, true, true);
            if (!kind.supports(reader.getWidth(0), reader.getHeight(0))) {
                throw new IOException("Unexpected copper print dimensions");
            }
            var params = reader.getDefaultReadParam();
            params.setSourceSubsampling(sample, sample, 0, 0);
            return reader.read(0, params);
        } finally {
            reader.dispose();
        }
    }
}
