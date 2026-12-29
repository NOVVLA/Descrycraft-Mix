package dev.descrycraft.descrycraft.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class PlateFilesTest {
    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 12, 29, 23, 51, 2);

    @TempDir
    Path game;

    @Test
    void pngRoundTripsEveryPixelWithoutInvertingRowsOrSwappingChannels() throws IOException {
        int w = 384, h = 240;
        int[] pixels = IntStream.range(0, w * h).map(i -> 0xFF000000 | i * 31).toArray();
        Path file = PlateFiles.save(game, w, h, pixels, WHEN);
        assertEquals(game.resolve("screenshots/descrycraft/copper-20261229-235102.png"), file);
        var decoded = ImageIO.read(file.toFile());
        assertEquals(w, decoded.getWidth());
        assertEquals(h, decoded.getHeight());
        assertArrayEquals(pixels, decoded.getRGB(0, 0, w, h, null, 0, w));
        assertArrayEquals(pixels, PlateFiles.load(file));
    }

    @Test
    void concurrentExportsRespectExistingFilesAndOneAnother() throws Exception {
        Path folder = Files.createDirectories(game.resolve(PlateFiles.FOLDER));
        Path existing = Files.writeString(folder.resolve("copper-20261229-235102.png"), "keep");
        try (var pool = Executors.newFixedThreadPool(4)) {
            var writes = IntStream.range(0, 8).mapToObj(i -> pool.submit(
                    () -> PlateFiles.save(game, 1, 1, new int[]{0xFF106080 + i}, WHEN))).toList();
            var files = new HashSet<Path>();
            for (int i = 0; i < writes.size(); i++) {
                Future<Path> write = writes.get(i);
                Path file = write.get();
                assertTrue(files.add(file));
                assertEquals(0xFF106080 + i, ImageIO.read(file.toFile()).getRGB(0, 0));
            }
        }
        assertEquals("keep", Files.readString(existing));
    }

    @Test
    void incompleteImageAndUnavailableDirectoryLeaveExistingDataAlone() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> PlateFiles.save(game, 2, 3, new int[5], WHEN));
        Path existing = Files.writeString(game.resolve("screenshots"), "occupied");
        assertThrows(IOException.class, () -> PlateFiles.save(game, 1, 1, new int[1], WHEN));
        assertEquals("occupied", Files.readString(existing));
    }

    @Test
    void albumListsOnlyPrintsInNewestFirstOrderIncludingDoubleDigitCopies() throws IOException {
        assertEquals(List.of(), PlateFiles.list(game));
        assertFalse(Files.exists(game.resolve(PlateFiles.FOLDER)));
        Path folder = Files.createDirectories(game.resolve(PlateFiles.FOLDER));
        String base = "copper-20261229-235102";
        Path first = Files.createFile(folder.resolve(base + ".png"));
        Path second = Files.createFile(folder.resolve(base + "-2.png"));
        Path tenth = Files.createFile(folder.resolve(base + "-10.png"));
        Path newer = Files.createFile(folder.resolve("copper-20261230-000000.png"));
        Files.createDirectory(folder.resolve(base + "-12.png"));
        Files.createFile(folder.resolve("screenshot.png"));
        Files.createFile(folder.resolve("copper-test.png"));
        Files.createFile(folder.resolve(base + ".png.part"));
        assertEquals(List.of(newer, tenth, second, first), PlateFiles.list(game));
    }

    @Test
    void albumRejectsInvalidPngWrongDimensionsAndOversizedFiles() throws IOException {
        Path wrongSize = PlateFiles.save(game, 2, 2, new int[4], WHEN);
        assertThrows(IOException.class, () -> PlateFiles.load(wrongSize));
        var folder = wrongSize.getParent();
        Path invalid = Files.writeString(folder.resolve("copper-20261229-123456.png"), "invalid");
        Path oversized = Files.write(folder.resolve("copper-20261229-130000.png"), new byte[1_048_577]);
        assertThrows(IOException.class, () -> PlateFiles.load(invalid));
        assertThrows(IOException.class, () -> PlateFiles.load(oversized));
        assertThrows(IOException.class, () -> PlateFiles.load(folder.resolve("copper-20261229-000000.png")));
    }
}
