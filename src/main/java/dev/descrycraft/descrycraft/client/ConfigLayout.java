package dev.descrycraft.descrycraft.client;

/** Geometry in scaled GUI pixels. Keep actions outside the scrolling content, even at 320x240. */
record ConfigLayout(int left, int top, int width, int height) {
    static final int ROW = 20;
    static final int GAP = 4;
    static final int LABEL_GAP = 8;
    static final int TAB_COUNT = 6;
    private static final int SIDE_WIDTH = 108;
    private static final int SIDE_GAP = 12;
    private static final int HEADER = 24;
    private static final int FOOTER = 28;

    static ConfigLayout fit(int screenWidth, int screenHeight) {
        int width = Math.min(508, screenWidth - 16);
        int height = Math.min(320, screenHeight - 12);
        return new ConfigLayout((screenWidth - width) / 2, (screenHeight - height) / 2, width, height);
    }

    boolean compact() {
        return width < 424 || height < HEADER + TAB_COUNT * (ROW + GAP) + FOOTER;
    }

    int tabWidth() {
        return compact() ? (width - 2 * GAP) / 3 : SIDE_WIDTH;
    }

    int tabX(int index) {
        return left + (compact() ? index % 3 * (tabWidth() + GAP) : 0);
    }

    int tabY(int index) {
        return top + HEADER + (compact() ? index / 3 : index) * (ROW + GAP);
    }

    int pageX() {
        return compact() ? left : left + SIDE_WIDTH + SIDE_GAP;
    }

    int pageY() {
        return top + HEADER + (compact() ? 2 * (ROW + GAP) + GAP : 0);
    }

    int pageWidth() {
        return width - (pageX() - left);
    }

    int pageHeight() {
        return top + height - FOOTER - pageY();
    }

    int actionWidth() {
        return Math.min(110, (width - 2 * GAP) / 3);
    }

    int actionX(int index) {
        int start = left + (width - 3 * actionWidth() - 2 * GAP) / 2;
        return start + index * (actionWidth() + GAP);
    }

    int actionY() {
        return top + height - ROW;
    }
}
