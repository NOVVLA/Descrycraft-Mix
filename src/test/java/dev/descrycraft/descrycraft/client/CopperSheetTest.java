package dev.descrycraft.descrycraft.client;

import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class CopperSheetTest {
    @Test
    void gridRespectsHeaderCaptionAndImageShape() {
        for (int w : new int[]{320, 321, 407, 480, 512, 640, 1280, 1920}) {
            for (int h : new int[]{200, 239, 240, 241, 300, 480, 1080}) {
                var layout = CopperSheet.Layout.fit(w, h);
                var area = new Rectangle(0, 24, w, h - 74);
                var tiles = new ArrayList<Rectangle>();
                for (int i = 0; i < CopperSheet.COUNT; i++) {
                    var tile = new Rectangle(layout.x(i), layout.y(i), layout.width(), layout.height());
                    assertTrue(area.contains(tile));
                    assertEquals((tile.width - 8) * 5, (tile.height - 20) * 8);
                    assertTrue(tiles.stream().noneMatch(tile::intersects));
                    tiles.add(tile);
                }
            }
        }
    }

    @Test
    void atlasSamplesCorrectPixelsEvenAfterMissingAndBrokenFiles(@TempDir Path game) throws IOException {
        int w = PlateFiles.WIDTH, h = PlateFiles.HEIGHT;
        int[] raster = IntStream.range(0, w * h).map(i -> 0xFF000000 | i * 37).toArray();
        var date = LocalDateTime.of(2026, 12, 30, 8, 30);
        Path first = PlateFiles.save(game, w, h, raster, date);
        Path missing = first.resolveSibling("copper-20261230-083001.png");
        Path broken = Files.writeString(first.resolveSibling("copper-20261230-083002.png"), "not an image");
        var sheet = CopperSheet.load(List.of(first, missing, broken, first, missing, first));
        assertEquals(0b101001, sheet.readable());
        int[] expected = new int[CopperSheet.WIDTH * CopperSheet.HEIGHT];
        for (int slot : new int[]{0, 3, 5}) {
            for (int y = 0; y < h; y += 2) for (int x = 0; x < w; x += 2) {
                int screenX = ((slot % 3) * w + x) / 2;
                int screenY = ((slot / 3) * h + y) / 2;
                expected[screenY * CopperSheet.WIDTH + screenX] = raster[y * w + x];
            }
        }
        assertArrayEquals(expected, sheet.pixels());
    }

    @Test
    void pagingStaysBoundedWhenTheLastSheetIsPartial() {
        assertEquals(0, CopperSheet.start(0));
        assertEquals(0, CopperSheet.start(5));
        assertEquals(6, CopperSheet.start(6));
        assertEquals(12, CopperSheet.start(14));
        assertThrows(IllegalArgumentException.class, () -> CopperSheet.load(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> CopperSheet.load(Collections.nCopies(7, Path.of("invalid.png"))));
    }
}
