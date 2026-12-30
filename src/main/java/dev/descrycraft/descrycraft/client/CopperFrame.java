package dev.descrycraft.descrycraft.client;

import java.util.List;

/** Pixel-art borders drawn inside the blank margins of a local travel print. */
enum CopperFrame {
    COPPER("copper", 0xFFF2DFBA, 0xFFAA734B, 0xFFD3B687, 0xFF402616),
    MOSS("moss", 0xFF203D36, 0xFFAFC681, 0xFF597F5A, 0xFFEED69C,
            ".....##", "...###+", "..##++.", "..#+...", ".+..##.", ".+###..", "+......"),
    NIGHT("night", 0xFF1A1D39, 0xFFFFDA8E, 0xFF716B99, 0xFFF6E5C4,
            "...#...", "...#...", "..#+#..", "##+++##", "..#+#..", "...#...", "...#..."),
    BLOSSOM("blossom", 0xFFF7DDCF, 0xFFC45367, 0xFFE9A091, 0xFF713348,
            "..##...", "..##.#.", "##..###", "##+++..", ".#+.+##", "..##.##", "..##...");

    private static final CopperFrame[] ORDER = values();
    final String key;
    final int paper;
    private final int outer;
    private final int inner;
    private final int edge;
    private final String[] motif;

    CopperFrame(String key, int paper, int outer, int inner, int edge, String... motif) {
        this.key = key;
        this.paper = paper;
        this.outer = outer;
        this.inner = inner;
        this.edge = edge;
        this.motif = motif;
    }

    CopperFrame next() {
        return ORDER[(ordinal() + 1) % ORDER.length];
    }

    @FunctionalInterface
    interface Surface {
        void fill(int x, int y, int width, int height, int argb);

        default void outline(int x, int y, int width, int height, int argb) {
            fill(x, y, width, 1, argb);
            fill(x, y + height - 1, width, 1, argb);
            fill(x, y + 1, 1, height - 2, argb);
            fill(x + width - 1, y + 1, 1, height - 2, argb);
        }
    }

    void paint(Surface sheet, int w, int h, List<CopperCollage.Panel> panels) {
        // The layout orders each scanline left to right. Redraw only the gaps so an
        // existing preview can change frames without copying or resampling any print.
        for (int y = 0; y < h; y++) {
            int start = 0;
            for (int i = 0; i < panels.size(); i++) {
                var p = panels.get(i);
                if (y < p.y() || y >= p.y() + p.height()) continue;
                sheet.fill(start, y, p.x() - start, 1, paper);
                start = p.x() + p.width();
            }
            sheet.fill(start, y, w - start, 1, paper);
        }
        sheet.outline(7, 7, w - 14, h - 14, outer);
        sheet.outline(10, 10, w - 20, h - 20, inner);
        if (motif.length > 0) {
            int across = Math.max(1, (w - 24) / 96);
            int down = Math.max(1, (h - 24) / 96);
            for (int i = 0; i <= across; i++) {
                int x = 12 + i * (w - 24) / across;
                stamp(sheet, x, 12);
                stamp(sheet, x, h - 12);
            }
            for (int i = 1; i < down; i++) {
                int y = 12 + i * (h - 24) / down;
                stamp(sheet, 12, y);
                stamp(sheet, w - 12, y);
            }
        }
        for (var p : panels) {
            sheet.outline(p.x() - 3, p.y() - 3, p.width() + 6, p.height() + 6, outer);
            sheet.outline(p.x() - 1, p.y() - 1, p.width() + 2, p.height() + 2, edge);
        }
    }

    private void stamp(Surface sheet, int x, int y) {
        sheet.fill(x - 9, y - 9, 18, 18, paper);
        for (int row = 0; row < motif.length; row++) {
            for (int col = 0; col < motif[row].length(); col++) {
                char mark = motif[row].charAt(col);
                if (mark == '.') continue;
                sheet.fill(x - 7 + 2 * col, y - 7 + 2 * row, 2, 2, mark == '#' ? outer : edge);
            }
        }
    }
}
