package dev.descrycraft.descrycraft.client;

/** A window on one saved image. Coordinates are GUI pixels and fractions of the original PNG. */
final class CopperZoom {
    private static final int[] STEPS = {100, 150, 200, 300, 400, 600, 800};
    private final int sourceWidth;
    private final int sourceHeight;
    private int width;
    private int height;
    private int level = 2;
    private double centerU = 0.5, centerV = 0.5;
    private Crop crop;

    record Crop(int x, int y, int width, int height, float u0, float u1, float v0, float v1) {
        boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    CopperZoom(int sourceWidth, int sourceHeight) {
        if (sourceWidth <= 0 || sourceHeight <= 0) throw new IllegalArgumentException("Empty image");
        this.sourceWidth = sourceWidth;
        this.sourceHeight = sourceHeight;
        resize(sourceWidth, sourceHeight);
    }

    Crop crop() { return crop; }
    int percent() { return STEPS[level]; }
    boolean canZoomOut() { return level > 0; }
    boolean canZoomIn() { return level < STEPS.length - 1; }

    void resize(int width, int height) {
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        update();
    }

    void fit() {
        level = 0;
        centerU = centerV = 0.5;
        update();
    }

    void zoom(int direction) {
        zoom(direction, width / 2.0, height / 2.0);
    }

    void zoom(int direction, double x, double y) {
        int next = Math.clamp(level + Integer.signum(direction), 0, STEPS.length - 1);
        if (next == level) return;
        // Keep the pixel under the cursor stationary until an edge is reached.
        double before = scale();
        level = next;
        double delta = 1 / before - 1 / scale();
        centerU += (x - width / 2.0) * delta / sourceWidth;
        centerV += (y - height / 2.0) * delta / sourceHeight;
        update();
    }

    void pan(double dx, double dy) {
        double scale = scale();
        centerU += dx / (sourceWidth * scale);
        centerV += dy / (sourceHeight * scale);
        update();
    }

    private double scale() {
        return Math.min((double) width / sourceWidth, (double) height / sourceHeight) * percent() / 100;
    }

    private void update() {
        double scale = scale();
        double w = sourceWidth * scale, h = sourceHeight * scale;
        double halfU = Math.min(1, width / w) / 2;
        double halfV = Math.min(1, height / h) / 2;
        centerU = Math.clamp(centerU, halfU, 1 - halfU);
        centerV = Math.clamp(centerV, halfV, 1 - halfV);
        int visibleW = Math.clamp(Math.round(w), 1, width);
        int visibleH = Math.clamp(Math.round(h), 1, height);
        crop = new Crop((width - visibleW) / 2, (height - visibleH) / 2, visibleW, visibleH,
                (float) (centerU - halfU), (float) (centerU + halfU),
                (float) (centerV - halfV), (float) (centerV + halfV));
    }
}
