package dev.descrycraft.descrycraft.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.IntBinaryOperator;
import java.util.stream.IntStream;

/** A flattened local keepsake. Every panel shows the full print in pick order. */
record CopperCollage(int width, int height, int[] pixels) {
    static final int MIN = 2;
    static final int MAX = 6;
    private static final int MARGIN = 24, GUTTER = 16, ROW_GAP = 20;
    private static final int W = PlateFiles.WIDTH, H = PlateFiles.HEIGHT;

    record Swap(int first, int second) {}

    static final class Selection {
        private static final int HISTORY_LIMIT = 32;
        private final List<Path> files = new ArrayList<>(MAX);
        private CopperFrame frame = CopperFrame.COPPER;
        // Only retain positions. No pixel snapshots or file references survive a change of picks.
        private final ArrayDeque<Swap> past = new ArrayDeque<>();
        private final ArrayDeque<Swap> future = new ArrayDeque<>();

        int count() { return files.size(); }
        int order(Path file) { return files.indexOf(file) + 1; }
        boolean ready() { return count() >= MIN; }
        List<Path> snapshot() { return List.copyOf(files); }
        CopperFrame frame() { return frame; }
        void nextFrame() { frame = frame.next(); }
        boolean canUndo() { return !past.isEmpty(); }
        boolean canRedo() { return !future.isEmpty(); }

        void swap(int first, int second) {
            if (first == second) return;
            Collections.swap(files, first, second);
            if (past.size() == HISTORY_LIMIT) past.removeFirst();
            past.addLast(new Swap(first, second));
            future.clear();
        }

        Swap undo() { return replay(past, future); }
        Swap redo() { return replay(future, past); }

        private Swap replay(ArrayDeque<Swap> from, ArrayDeque<Swap> to) {
            var move = from.removeLast();
            Collections.swap(files, move.first, move.second);
            to.addLast(move);
            return move;
        }

        private void forgetMoves() {
            past.clear();
            future.clear();
        }

        void clear() {
            files.clear();
            forgetMoves();
        }

        void toggle(Path file) {
            if (!files.remove(file)) {
                if (files.size() == MAX) return;
                files.add(file);
            }
            forgetMoves();
        }
    }

    record Panel(int x, int y, int width) {
        int height() { return width * 5 / 8; }

        // Invert mount's nearest-neighbour sampling. This is the first output
        // column/row that belongs to source pixel i, including exact half-pixel ties.
        private static int boundary(int i, int source, int output) {
            return (2 * i * output + source - 1) / (2 * source);
        }

        int left(int i) { return x + boundary(i, W, width); }
        int top(int j) { return y + boundary(j, H, height()); }
    }

    @FunctionalInterface
    interface PixelWriter {
        void put(int x, int y, int color);
    }

    /** All layouts display prints at native size or larger. Exchange matching source
     * pixels in place, including their repeated samples in a larger feature panel. */
    static void swap(Panel a, Panel b, IntBinaryOperator read, PixelWriter write) {
        if (a.equals(b)) return;
        for (int j = 0; j < H; j++) {
            int y1 = a.top(j), y2 = b.top(j);
            int end1 = a.top(j + 1), end2 = b.top(j + 1);
            for (int i = 0; i < W; i++) {
                int x1 = a.left(i), x2 = b.left(i);
                int first = read.applyAsInt(x1, y1), second = read.applyAsInt(x2, y2);
                for (int y = y1; y < end1; y++) {
                    for (int x = x1; x < a.left(i + 1); x++) write.put(x, y, second);
                }
                for (int y = y2; y < end2; y++) {
                    for (int x = x2; x < b.left(i + 1); x++) write.put(x, y, first);
                }
            }
        }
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
        return compose(prints, CopperFrame.COPPER);
    }

    static CopperCollage compose(List<Path> prints, CopperFrame frame) throws IOException {
        var panels = layout(prints.size());
        var size = size(panels);
        int width = size.width(), height = size.height();
        var result = new CopperCollage(width, height, new int[width * height]);
        frame.paint(result::fill, width, height, panels);
        for (int i = 0; i < prints.size(); i++) {
            result.mount(panels.get(i), PlateFiles.load(prints.get(i)));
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

    void fill(int x, int y, int w, int h, int color) {
        for (int dy = y; dy < y + h; dy++) {
            int start = dy * width + x;
            Arrays.fill(pixels, start, start + w, color);
        }
    }
}
