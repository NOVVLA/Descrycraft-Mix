package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.network.GogglePayload.Splat;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Exercises the client cache without loading any renderer classes on the test server. */
public final class SplatHistoryCheck {
    private static int resolved(SplatHistory history, int tick) {
        int[] count = {0};
        history.expire(tick);
        history.visit(patch -> { if (patch.formed()) count[0]++; });
        return count[0];
    }

    public static void run() {
        var history = new SplatHistory();
        for (int i = 0; i < 12; i++) {
            double offset = (i + 1) / 16.0;
            var front = Splat.of(BlockPos.ZERO, new Vec3(offset, 0.5, 0), Direction.NORTH, true, true);
            var side = Splat.of(BlockPos.ZERO, new Vec3(1, 0.5, offset), Direction.EAST, true, false);
            var weak = Splat.of(BlockPos.ZERO, front.point(), Direction.NORTH, true, false);
            history.update(List.of(weak, front, front, side), i * 5);
            int expected = i < 3 ? 0 : i < 11 ? 1 : 2;
            if (resolved(history, i * 5) != expected) throw new AssertionError("Wrong exposure at " + i);
            if (i == 3) history.visit(patch -> {
                if (patch.formed() && (patch.dotAlpha(0) >= patch.dotAlpha(5)
                        || patch.faceAlpha(15) != 0 || patch.faceAlpha(20) != 0.5F || patch.faceAlpha(25) != 1))
                    throw new AssertionError("Contour did not fade in");
            });
        }
        if (resolved(history, 55 + 3599) != 2 || resolved(history, 55 + 3600) != 0 || !history.empty())
            throw new AssertionError("Contour lifetime");
        var body = Splat.of(BlockPos.ZERO, Vec3.ZERO, null, false, true);
        history.update(List.of(body), 4000);
        if (resolved(history, 4030) != 0 || !history.empty()) throw new AssertionError("Stale living echo");
    }
}
