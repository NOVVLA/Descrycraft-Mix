package dev.descrycraft.descrycraft.client;

import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class CopperCollageTest {
    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 12, 30, 16, 3, 13);

    @Test
    void selectionIsOrderedBoundedAndIndependentFromAnOpenPreview() {
        var files = IntStream.range(0, 7).mapToObj(i -> Path.of(i + ".png")).toList();
        var picks = new CopperCollage.Selection();
        picks.toggle(files.get(2));
        assertFalse(picks.ready());
        picks.toggle(files.getFirst());
        assertTrue(picks.ready());
        var snapshot = picks.snapshot();
        picks.toggle(files.get(2));
        assertEquals(1, picks.order(files.getFirst()));
        assertEquals(0, picks.order(files.get(2)));
        files.subList(1, 7).forEach(picks::toggle);
        assertEquals(6, picks.count());
        assertEquals(0, picks.order(files.getLast()));
        picks.clear();
        assertFalse(picks.ready());
        assertEquals(List.of(files.get(2), files.getFirst()), snapshot);
    }

    @Test
    void pickerRemembersReorderedFilesAndFrameWithoutChangingSnapshots() {
        var picks = new CopperCollage.Selection();
        var files = List.of(Path.of("a.png"), Path.of("b.png"), Path.of("c.png"));
        files.forEach(picks::toggle);
        var initial = picks.snapshot();
        assertSame(CopperFrame.COPPER, picks.frame());
        picks.nextFrame();
        picks.swap(0, 2);
        assertEquals(files.reversed(), picks.snapshot());
        assertEquals(files, initial);
        assertEquals(3, picks.order(files.getFirst()));
        picks.toggle(files.get(1));
        assertEquals(2, picks.order(files.getFirst()));
        assertSame(CopperFrame.MOSS, picks.frame());
        assertSame(CopperFrame.COPPER, new CopperCollage.Selection().frame());
    }

    @Test
    void undoAndRedoFollowSwapOrderWithoutChangingFramesOrSelections() {
        var picks = new CopperCollage.Selection();
        var a = Path.of("a.png");
        var b = Path.of("b.png");
        var c = Path.of("c.png");
        List.of(a, b, c).forEach(picks::toggle);
        assertFalse(picks.canUndo() || picks.canRedo());
        picks.swap(0, 1);
        picks.swap(1, 2);
        picks.nextFrame();
        assertEquals(List.of(b, c, a), picks.snapshot());
        assertEquals(new CopperCollage.Swap(1, 2), picks.undo());
        assertEquals(List.of(b, a, c), picks.snapshot());
        assertTrue(picks.canUndo() && picks.canRedo());
        assertEquals(new CopperCollage.Swap(0, 1), picks.undo());
        assertEquals(List.of(a, b, c), picks.snapshot());
        assertFalse(picks.canUndo());
        assertEquals(new CopperCollage.Swap(0, 1), picks.redo());
        assertEquals(new CopperCollage.Swap(1, 2), picks.redo());
        assertEquals(List.of(b, c, a), picks.snapshot());
        assertFalse(picks.canRedo());
        assertSame(CopperFrame.MOSS, picks.frame());
        picks.undo();
        picks.swap(0, 0);
        assertTrue(picks.canRedo());
        picks.swap(0, 2);
        assertFalse(picks.canRedo());
        assertEquals(List.of(c, a, b), picks.snapshot());
        picks.undo();
        picks.toggle(b);
        assertFalse(picks.canUndo() || picks.canRedo());
        picks.swap(0, 1);
        picks.clear();
        assertFalse(picks.canUndo() || picks.canRedo());
    }

    @Test
    void swapHistoryStaysBoundedAndIgnoresRejectedPicks() {
        var picks = new CopperCollage.Selection();
        for (int n = 0; n < CopperCollage.MAX; n++) picks.toggle(Path.of(n + ".png"));
        picks.swap(1, 2);
        var oldest = picks.snapshot();
        for (int n = 0; n < 32; n++) picks.swap(0, n % 5 + 1);
        var newest = picks.snapshot();
        picks.toggle(Path.of("seventh.png"));
        for (int n = 0; n < 32; n++) picks.undo();
        assertFalse(picks.canUndo());
        assertEquals(oldest, picks.snapshot());
        for (int n = 0; n < 32; n++) picks.redo();
        assertFalse(picks.canRedo());
        assertEquals(newest, picks.snapshot());
    }

    @Test
    void everyPairSwapsLosslesslyInPlaceIncludingLargePanels(@TempDir Path game) throws IOException {
        var photos = new ArrayList<Path>();
        for (int i = 0; i < 6; i++) {
            int seed = i * 21121387;
            int[] print = IntStream.range(0, 384 * 240).map(n -> seed + n * 178673).toArray();
            photos.add(PlateFiles.save(game, 384, 240, print, WHEN));
        }
        for (int count = 2; count <= 6; count++) {
            var picks = new CopperCollage.Selection();
            photos.subList(0, count).forEach(picks::toggle);
            picks.nextFrame();
            picks.nextFrame();
            var preview = CopperCollage.compose(picks.snapshot(), picks.frame());
            int[] initial = preview.pixels().clone();
            var panels = CopperCollage.layout(count);
            for (var panel : panels) {
                assertTrue(panel.width() >= PlateFiles.WIDTH && panel.height() >= PlateFiles.HEIGHT);
            }
            for (int first = 0; first < count; first++) {
                for (int second = first + 1; second < count; second++) {
                    for (int pass = 0; pass < 2; pass++) {
                        CopperCollage.swap(panels.get(first), panels.get(second),
                                (x, y) -> preview.pixels()[x + y * preview.width()],
                                (x, y, color) -> preview.pixels()[x + y * preview.width()] = color);
                        picks.swap(first, second);
                        int[] expected = pass == 0
                                ? CopperCollage.compose(picks.snapshot(), picks.frame()).pixels() : initial;
                        assertArrayEquals(expected, preview.pixels(),
                                "Layout " + count + ", panels " + first + " and " + second + ", pass " + pass);
                    }
                }
            }
        }
    }

    @Test
    void everyLayoutKeepsWholeImagesInPickOrderWithoutOverlap(@TempDir Path game) throws IOException {
        var files = new ArrayList<Path>();
        for (int i = 0; i < 6; i++) {
            int[] image = new int[384 * 240];
            Arrays.fill(image, 0xFF403020 + i);
            image[0] = 0xFFAA1200 + i;
            image[image.length - 1] = 0xFF34AA00 + i;
            files.add(PlateFiles.save(game, 384, 240, image, WHEN));
        }
        for (int count = 2; count <= 6; count++) {
            var result = CopperCollage.compose(files.subList(0, count));
            var panels = CopperCollage.layout(count);
            var occupied = new ArrayList<Rectangle>();
            var area = new Rectangle(0, 0, result.width(), result.height());
            assertEquals(count, panels.size());
            for (int i = 0; i < count; i++) {
                var panel = panels.get(i);
                var rect = new Rectangle(panel.x(), panel.y(), panel.width(), panel.height());
                assertEquals(rect.width * 5, rect.height * 8);
                assertTrue(area.contains(rect));
                assertTrue(occupied.stream().noneMatch(rect::intersects));
                occupied.add(rect);
                int start = rect.y * result.width() + rect.x;
                assertEquals(0xFFAA1200 + i, result.pixels()[start]);
                assertEquals(0xFF403020 + i, result.pixels()[start + result.width() * 3 + 3]);
                assertEquals(0xFF34AA00 + i, result.pixels()[start + result.width() * (rect.height - 1) + rect.width - 1]);
            }
        }
    }

    @Test
    void allFramesKeepEveryPhotoPixelAndRestoreTheOriginalCopperBorder(@TempDir Path game) throws IOException {
        var photos = new ArrayList<Path>();
        for (int i = 0; i < 6; i++) {
            int seed = i * 45673;
            int[] pixels = IntStream.range(0, 384 * 240).map(n -> seed + n * 86983).toArray();
            photos.add(PlateFiles.save(game, 384, 240, pixels, WHEN));
        }
        for (int count = 2; count <= 6; count++) {
            var original = CopperCollage.compose(photos.subList(0, count));
            var initial = original.pixels().clone();
            var frame = CopperFrame.COPPER;
            var current = new CopperCollage(original.width(), original.height(), initial.clone());
            var panels = CopperCollage.layout(count);
            for (int change = 0; change < CopperFrame.values().length; change++) {
                frame = frame.next();
                frame.paint(current::fill, current.width(), current.height(), panels);
                assertEquals(frame.paper, current.pixels()[0]);
                assertEquals(original.width(), current.width());
                assertEquals(original.height(), current.height());
                for (var panel : panels) {
                    for (int y = panel.y(); y < panel.y() + panel.height(); y++) {
                        int start = y * original.width() + panel.x();
                        int end = start + panel.width();
                        assertEquals(-1, Arrays.mismatch(initial, start, end, current.pixels(), start, end));
                    }
                }
            }
            assertSame(CopperFrame.COPPER, frame);
            assertArrayEquals(initial, current.pixels());
            assertArrayEquals(initial, original.pixels());
        }
    }

    @Test
    void eachLayoutCanBeReopenedWithoutTheOriginals(@TempDir Path game) throws IOException {
        var photos = new ArrayList<Path>();
        var other = game.resolve("source");
        int[] pixels = new int[384 * 240];
        for (int i = 0; i < 6; i++) {
            Arrays.fill(pixels, 0xFF305070 + i * 9);
            photos.add(PlateFiles.save(other, 384, 240, pixels, WHEN));
        }
        for (int i = 2; i <= 6; i++) {
            var made = CopperCollage.compose(photos.subList(0, i));
            Path saved = PlateFiles.saveCollage(game, made, WHEN);
            var view = PlateFiles.loadCollage(saved);
            assertEquals(made.width(), view.width());
            assertEquals(made.height(), view.height());
            assertArrayEquals(made.pixels(), view.pixels());
            assertThrows(IOException.class, () -> PlateFiles.load(saved));
            assertThrows(IOException.class, () -> PlateFiles.thumbnail(saved));
        }
        assertTrue(PlateFiles.list(game).isEmpty());
        assertEquals(5, PlateFiles.listCollages(game).size());
    }

    @Test
    void exportsDoNotEnterThePickerOrReplaceAnything(@TempDir Path game) throws IOException {
        int[] clear = new int[384 * 240];
        var a = PlateFiles.save(game, 384, 240, clear, WHEN);
        var b = PlateFiles.save(game, 384, 240, clear, WHEN);
        byte[] before = Files.readAllBytes(a);
        var collage = CopperCollage.compose(List.of(b, a));
        assertTrue(Arrays.stream(collage.pixels()).allMatch(pixel -> pixel >>> 24 == 255));
        var existing = Files.writeString(a.resolveSibling("collage-20261230-160313.png"), "keep");
        var exported = PlateFiles.saveCollage(game, collage, WHEN);
        assertEquals("collage-20261230-160313-1.png", exported.getFileName().toString());
        assertEquals("keep", Files.readString(existing));
        assertArrayEquals(before, Files.readAllBytes(a));
        assertEquals(List.of(b, a), PlateFiles.list(game));
        assertEquals(List.of(exported, existing), PlateFiles.listCollages(game));
        assertThrows(IOException.class, () -> PlateFiles.loadCollage(existing));
        var image = ImageIO.read(exported.toFile());
        assertArrayEquals(collage.pixels(), image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()));
    }

    @Test
    void tooFewTooManyOrMissingPrintsCannotProducePartialOutput(@TempDir Path game) throws IOException {
        assertThrows(IllegalArgumentException.class, () -> CopperCollage.layout(1));
        assertThrows(IllegalArgumentException.class, () -> CopperCollage.layout(7));
        var a = PlateFiles.save(game, 384, 240, new int[384 * 240], WHEN);
        assertThrows(IOException.class, () -> CopperCollage.compose(List.of(a, a.resolveSibling("copper-20000101-000000.png"))));
        try (var files = Files.list(a.getParent())) {
            assertEquals(List.of(a), files.toList());
        }
    }
}
