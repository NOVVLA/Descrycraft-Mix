package dev.descrycraft.descrycraft.client;

import java.util.Arrays;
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

    void paint(CopperCollage sheet, List<CopperCollage.Panel> panels) {
        Arrays.fill(sheet.pixels(), paper);
        int w = sheet.width(), h = sheet.height();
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

    private void stamp(CopperCollage sheet, int x, int y) {
        int[] pixels = sheet.pixels();
        int w = sheet.width();
        for (int row = -9; row < 9; row++) {
            int middle = (y + row) * w + x;
            Arrays.fill(pixels, middle - 9, middle + 9, paper);
        }
        for (int row = 0; row < motif.length; row++) {
            for (int col = 0; col < motif[row].length(); col++) {
                char mark = motif[row].charAt(col);
                if (mark == '.') continue;
                int at = (y - 7 + 2 * row) * w + x - 7 + 2 * col;
                pixels[at] = pixels[at + 1] = pixels[at + w] = pixels[at + w + 1] = mark == '#' ? outer : edge;
            }
        }
    }
}
