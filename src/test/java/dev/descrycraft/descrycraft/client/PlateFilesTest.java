package dev.descrycraft.descrycraft.client;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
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
    void galleryIsIndependentAndOnlyDecodesExpectedCollageDimensions() throws IOException {
        assertTrue(PlateFiles.listCollages(game).isEmpty());
        assertFalse(Files.exists(game.resolve(PlateFiles.FOLDER)));
        Path print = PlateFiles.save(game, 384, 240, new int[384 * 240], WHEN);
        Path folder = print.getParent();
        String stem = "collage-20261229-235102";
        Path wrong = Files.copy(print, folder.resolve(stem + ".png"));
        Path second = Files.createFile(folder.resolve(stem + "-2.png"));
        Path tenth = Files.createFile(folder.resolve(stem + "-10.png"));
        Path tooBig = Files.write(folder.resolve("collage-20261230-101010.png"), new byte[4 * 1024 * 1024 + 1]);
        Files.createFile(folder.resolve(stem + "-0.png"));
        Files.createDirectory(folder.resolve(stem + "-3.png"));
        Files.createFile(folder.resolve("collage-edit.png"));
        assertEquals(List.of(tooBig, tenth, second, wrong), PlateFiles.listCollages(game));
        assertEquals(List.of(print), PlateFiles.list(game));
        assertThrows(IOException.class, () -> PlateFiles.loadCollage(print));
        assertThrows(IOException.class, () -> PlateFiles.loadCollage(wrong));
        assertThrows(IOException.class, () -> PlateFiles.loadCollage(tooBig));
    }

    @Test
    void linkedCollageIsExcludedFromGalleryAndCannotBeOpened() throws IOException {
        Path print = PlateFiles.save(game, 384, 240, new int[384 * 240], WHEN);
        Path file = PlateFiles.saveCollage(game, CopperCollage.compose(List.of(print, print)), WHEN);
        Path link = file.resolveSibling("collage-20261229-235102-1.png");
        link(link, file);
        assertEquals(List.of(file), PlateFiles.listCollages(game));
        assertThrows(IOException.class, () -> PlateFiles.loadCollage(link));
    }

    @Test
    void linkedAlbumCannotRedirectExportsOrPageReads() throws IOException {
        Path other = Files.createDirectory(game.resolve("other"));
        Path existing = PlateFiles.save(other, 384, 240, new int[384 * 240], WHEN);
        Path folder = game.resolve(PlateFiles.FOLDER);
        Files.createDirectories(folder.getParent());
        link(folder, existing.getParent());
        assertThrows(IOException.class, () -> PlateFiles.list(game));
        assertThrows(IOException.class, () -> PlateFiles.listCollages(game));
        assertThrows(IOException.class, () -> PlateFiles.load(folder.resolve(existing.getFileName())));
        assertThrows(IOException.class, () -> PlateFiles.save(game, 1, 1, new int[1], WHEN));
        assertEquals(List.of(existing), PlateFiles.list(other));
    }

    @Test
    void aLinkedPrintIsNeitherReadNorOverwritten() throws IOException {
        Path target = Files.writeString(game.resolve("keep.txt"), "unchanged");
        Path linked = Files.createDirectories(game.resolve(PlateFiles.FOLDER)).resolve("copper-20261229-235102.png");
        link(linked, target);
        assertEquals(List.of(), PlateFiles.list(game));
        assertThrows(IOException.class, () -> PlateFiles.load(linked));
        var exported = PlateFiles.save(game, 1, 1, new int[1], WHEN);
        assertEquals("copper-20261229-235102-1.png", exported.getFileName().toString());
        assertEquals("unchanged", Files.readString(target));
        assertTrue(Files.isSymbolicLink(linked));
    }

    private static void link(Path file, Path target) throws IOException {
        try {
            Files.createSymbolicLink(file, target);
        } catch (FileSystemException | UnsupportedOperationException unsupported) {
            Assumptions.abort("Symbolic links unavailable on this system");
        }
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
