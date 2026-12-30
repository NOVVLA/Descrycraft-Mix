package dev.descrycraft.descrycraft.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/** A flattened local keepsake. Every panel shows the full print in pick order. */
record CopperCollage(int width, int height, int[] pixels) {
    static final int MIN = 2;
    static final int MAX = 6;
    private static final int MARGIN = 24, GUTTER = 16, ROW_GAP = 20;
    private static final int W = PlateFiles.WIDTH, H = PlateFiles.HEIGHT;

    static final class Selection {
        private final List<Path> files = new ArrayList<>(MAX);

        int count() { return files.size(); }
        int order(Path file) { return files.indexOf(file) + 1; }
        boolean ready() { return count() >= MIN; }
        List<Path> snapshot() { return List.copyOf(files); }
        void clear() { files.clear(); }

        void toggle(Path file) {
            if (!files.remove(file) && files.size() < MAX) files.add(file);
        }
    }

    record Panel(int x, int y, int width) {
        int height() { return width * 5 / 8; }
    }

    static List<Panel> layout(int size) {
        if (size < MIN || size > MAX) throw new IllegalArgumentException("Pick two to six copper prints");
        if (size == 3) {
            int feature = (H * 2 + ROW_GAP) * 8 / 5;
            return List.of(new Panel(MARGIN, MARGIN, feature),
                    new Panel(MARGIN + feature + GUTTER, MARGIN, W),
                    new Panel(MARGIN + feature + GUTTER, MARGIN + H + ROW_GAP, W));
        }
        // For five prints the first pair spans the same width as the last three.
        int columns = size == 6 ? 3 : 2;
        int topWidth = size == 5 ? (3 * W + GUTTER) / 2 : W;
        int secondRow = MARGIN + topWidth * 5 / 8 + ROW_GAP;
        Panel[] panels = new Panel[size];
        for (int i = 0; i < size; i++) {
            panels[i] = i < columns
                    ? new Panel(MARGIN + i * (topWidth + GUTTER), MARGIN, topWidth)
                    : new Panel(MARGIN + (i - columns) * (W + GUTTER), secondRow, W);
        }
        return List.of(panels);
    }

    private record Size(int width, int height) {}

    private static Size size(List<Panel> panels) {
        int width = panels.stream().mapToInt(p -> p.x + p.width).max().orElseThrow() + MARGIN;
        int height = panels.stream().mapToInt(p -> p.y + p.height()).max().orElseThrow() + MARGIN;
        return new Size(width, height);
    }

    // Keep the reader in sync with the writer without trusting a PNG's claimed pixel count.
    private static final List<Size> SIZES = IntStream.rangeClosed(MIN, MAX)
            .mapToObj(count -> size(layout(count))).toList();

    static boolean supports(int width, int height) {
        return SIZES.contains(new Size(width, height));
    }

    static CopperCollage compose(List<Path> prints) throws IOException {
        var panels = layout(prints.size());
        var size = size(panels);
        int width = size.width(), height = size.height();
        var result = new CopperCollage(width, height, new int[width * height]);
        CopperFrame.COPPER.paint(result, panels);
        for (int i = 0; i < prints.size(); i++) {
            result.mount(panels.get(i), PlateFiles.load(prints.get(i)));
        }
        return result;
    }

    /** Keep the exact same developed prints even if an original changes after opening the preview. */
    CopperCollage withFrame(CopperFrame frame, int count) {
        var panels = layout(count);
        if (!size(panels).equals(new Size(width, height))) throw new IllegalArgumentException("Wrong collage layout");
        var result = new CopperCollage(width, height, new int[pixels.length]);
        frame.paint(result, panels);
        for (var panel : panels) {
            for (int y = 0; y < panel.height(); y++) {
                int row = (panel.y + y) * width + panel.x;
                System.arraycopy(pixels, row, result.pixels, row, panel.width);
            }
        }
        return result;
    }

    private void mount(Panel panel, int[] original) {
        int w = panel.width, h = panel.height();
        for (int y = 0; y < h; y++) {
            int row = (panel.y + y) * width + panel.x;
            int src = (2 * y + 1) * H / (2 * h) * W;
            for (int x = 0; x < w; x++) {
                // Nearest-neighbour keeps the square pixels and grain of the original.
                int color = original[src + (2 * x + 1) * W / (2 * w)];
                pixels[row + x] = onPaper(color);
            }
        }
    }

    // Imported transparent pixels must look the same on screen and in the saved PNG.
    private static int onPaper(int color) {
        int alpha = color >>> 24;
        if (alpha == 255) return color;
        int flat = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int src = color >>> shift & 255, dst = CopperFrame.COPPER.paper >>> shift & 255;
            flat |= ((src * alpha + dst * (255 - alpha) + 127) / 255) << shift;
        }
        return flat;
    }

    void outline(int x, int y, int w, int h, int color) {
        for (int dx = x; dx < x + w; dx++) {
            pixels[y * width + dx] = pixels[(y + h - 1) * width + dx] = color;
        }
        for (int dy = y; dy < y + h; dy++) {
            pixels[dy * width + x] = pixels[dy * width + x + w - 1] = color;
        }
    }
}
