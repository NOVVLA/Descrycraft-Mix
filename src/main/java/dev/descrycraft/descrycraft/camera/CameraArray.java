package dev.descrycraft.descrycraft.camera;

import dev.descrycraft.descrycraft.registry.ModBlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** Connected lenses, not a flood fill of the blocks used to build the boom. */
public final class CameraArray {
    public static final int LIMIT = 16;
    private static final int REACH = 32, OFFSET = 2;
    private static final int HOUSING = 4;

    private CameraArray() {}

    record Mount(Direction arm, int bottom) {}

    // Cross-section from the tip back towards the support. Only the first two
    // columns must overhang; the third can be a grounded pillar or more beam.
    private static Mount overhang(ServerLevel level, BlockPos tip, Direction arm, int previousBottom) {
        var inner = tip.relative(arm);
        boolean connected = previousBottom >= 0;
        if (!level.hasChunkAt(inner) || (!connected && !level.hasChunkAt(inner.relative(arm)))) return null;
        for (int dy = 0; dy <= HOUSING && !connected; dy++) {
            var at = tip.above(dy);
            if (!structural(level, at)) break;
            connected = beam(level, at, arm);
        }
        boolean solidTip = true;
        for (int depth = 1; depth <= HOUSING + 1; depth++) {
            var a = tip.below(depth);
            var b = inner.below(depth);
            if (!level.isInWorldBounds(a.below())) return null;
            if (level.isEmptyBlock(a) && level.isEmptyBlock(b)) {
                if (!connected) return null;
                if (level.isEmptyBlock(a.below()) && level.isEmptyBlock(b.below())) {
                    return new Mount(arm, depth - 1);
                }
                // Removing a layer inside a known shell does not turn its bottom into terrain.
                if (depth >= previousBottom) return null;
            }
            if (!connected) {
                solidTip &= structural(level, a);
                if (solidTip && beam(level, a, arm)) connected = true;
            }
        }
        return null;
    }

    private static boolean structural(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean beam(ServerLevel level, BlockPos tip, Direction arm) {
        return structural(level, tip.relative(arm)) && structural(level, tip.relative(arm, 2));
    }

    private static Mount mounted(ServerLevel level, FieldCamera camera) {
        var pos = camera.getBlockPos();
        var installed = camera.mount();
        if (installed != null) {
            var current = overhang(level, pos, installed.arm(), installed.bottom());
            if (current != null) return current;
        }
        for (var arm : Direction.Plane.HORIZONTAL) {
            var current = overhang(level, pos, arm, -1);
            if (current != null) return current;
        }
        return null;
    }

    static List<BlockPos> find(ServerLevel level, BlockPos start, Direction front) {
        if (front.getAxis().isVertical() || !(level.getBlockEntity(start) instanceof FieldCamera origin)
                || !origin.getBlockState().is(ModBlocks.FIELD_CAMERA.get()) || !origin.ready(8)) return List.of(start);
        var firstArm = mounted(level, origin);
        if (firstArm == null) return List.of(start);
        var arms = new HashMap<FieldCamera, Mount>();
        arms.put(origin, firstArm);
        var right = front.getClockWise();
        boolean alongX = right.getStepX() != 0;
        int rx = alongX ? REACH : OFFSET, rz = alongX ? OFFSET : REACH;
        var lenses = new ArrayList<BlockPos>();
        lenses.add(start);
        for (int i = 0; i < lenses.size(); i++) {
            var p = lenses.get(i);
            for (int x = (p.getX() - rx) >> 4; x <= (p.getX() + rx) >> 4; x++) {
                for (int z = (p.getZ() - rz) >> 4; z <= (p.getZ() + rz) >> 4; z++) {
                    var chunk = level.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) continue;
                    for (var block : chunk.getBlockEntities().values()) {
                        if (!(block instanceof FieldCamera camera) || camera.isRemoved()) continue;
                        var q = camera.getBlockPos();
                        int dx = Math.abs(q.getX() - p.getX()), dz = Math.abs(q.getZ() - p.getZ());
                        int span = alongX ? dx : dz;
                        int offset = Math.max(Math.abs(q.getY() - p.getY()), alongX ? dz : dx);
                        if (span < 2 || span > REACH || offset > OFFSET || offset >= span || lenses.contains(q)) continue;
                        var state = camera.getBlockState();
                        if (!state.is(ModBlocks.FIELD_CAMERA.get()) || state.getValue(FieldCameraBlock.FACING) != front
                                || !camera.ready(8)) continue;
                        var arm = mounted(level, camera);
                        if (arm == null) continue;
                        arms.put(camera, arm);
                        // Reject oversized components consistently, never send a click-dependent subset.
                        if (lenses.size() == LIMIT) return List.of(start);
                        lenses.add(q);
                    }
                }
            }
        }
        // A lone camera or a rejected, oversized group cannot acquire installation history.
        if (lenses.size() > 1) arms.forEach(FieldCamera::installArm);
        lenses.sort(Comparator.<BlockPos>comparingInt(p -> p.getX() * right.getStepX() + p.getZ() * right.getStepZ())
                .thenComparing(BlockPos::compareTo));
        return List.copyOf(lenses);
    }
}
