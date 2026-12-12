package dev.descrycraft.descrycraft.camera;

/** Camera-local voxel walk. The two lens planes sit at the middle and the front of their blocks. */
public final class CameraRay {
    public static final int MASK = (1 << 17) - 1;
    public double depth, u, v;
    public int side;

    public interface Cells {
        int at(int index);
    }

    public static int index(int x, int y, int z) {
        return (x + 32) | ((y + 32) << 6) | (z << 12);
    }

    public int trace(Cells cells, boolean copper, double dx, double dy) {
        int x = 0, y = 0, z = 0;
        int sx = dx < 0 ? -1 : 1, sy = dy < 0 ? -1 : 1;
        double mx = 1 / Math.abs(dx), my = 1 / Math.abs(dy);
        double tx = mx * 0.5, ty = my * 0.5, tz = copper ? 0.5 : 0;
        while (z < Photograph.RANGE) {
            if (tz <= tx && tz <= ty) {
                side = 2;
                depth = tz++;
                z++;
            } else if (tx < ty) {
                side = 0;
                depth = tx;
                tx += mx;
                x += sx;
            } else {
                side = 1;
                depth = ty;
                ty += my;
                y += sy;
            }
            int code = cells.at(index(x, y, z));
            if (code == 0) continue;
            double along = depth + (copper ? 0.5 : 1) - z;
            u = side == 0 ? along : dx * depth - x + 0.5;
            v = side == 1 ? along : 0.5 - (dy * depth - y);
            return code;
        }
        depth = Photograph.RANGE + 1;
        return 0;
    }
}
