package dev.descrycraft.descrycraft.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** A contact sheet for one page. Decode each file serially into the same small atlas. */
record CopperSheet(int[] pixels, int readable) {
    static final int COLUMNS = 3, ROWS = 2, COUNT = COLUMNS * ROWS;
    private static final int TILE_W = PlateFiles.WIDTH / 2, TILE_H = PlateFiles.HEIGHT / 2;
    static final int WIDTH = COLUMNS * TILE_W, HEIGHT = ROWS * TILE_H;

    static CopperSheet load(List<Path> page) {
        if (page.isEmpty() || page.size() > COUNT) throw new IllegalArgumentException("Invalid sheet size");
        int[] pixels = new int[WIDTH * HEIGHT];
        int readable = 0;
        for (int slot = 0; slot < page.size(); slot++) {
            int[] thumb;
            try {
                thumb = PlateFiles.thumbnail(page.get(slot));
            } catch (IOException | RuntimeException unreadable) {
                // Files can disappear or become unreadable while the album is open.
                // The slot stays in place so the other prints retain their numbers.
                continue;
            }
            int offset = (slot / COLUMNS) * TILE_H * WIDTH + (slot % COLUMNS) * TILE_W;
            for (int y = 0; y < TILE_H; y++) {
                System.arraycopy(thumb, y * TILE_W, pixels, offset + y * WIDTH, TILE_W);
            }
            readable |= 1 << slot;
        }
        return new CopperSheet(pixels, readable);
    }

    static int start(int index) {
        return index - index % COUNT;
    }

    /** Leave the title, caption and bottom buttons clear at the smallest GUI scale. */
    record Layout(int left, int top, int width, int height) {
        private static final int GAP = 6;

        static Layout fit(int screenWidth, int screenHeight) {
            int available = screenHeight - 74;
            int maxW = (screenWidth - 20 - (COLUMNS - 1) * GAP) / COLUMNS;
            int maxH = (available - (ROWS - 1) * GAP) / ROWS;
            int scale = Math.clamp(Math.min((maxW - 8) / 8, (maxH - 20) / 5), 1, 36);
            int w = 8 * scale + 8, h = 5 * scale + 20;
            int left = (screenWidth - COLUMNS * w - (COLUMNS - 1) * GAP) / 2;
            int top = 24 + (available - ROWS * h - (ROWS - 1) * GAP) / 2;
            return new Layout(left, top, w, h);
        }

        int x(int slot) { return left + (slot % COLUMNS) * (width + GAP); }
        int y(int slot) { return top + (slot / COLUMNS) * (height + GAP); }
    }
}
