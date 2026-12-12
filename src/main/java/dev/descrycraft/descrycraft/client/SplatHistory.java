package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.network.GogglePayload.Splat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** World-space observations. Keep passing noise from displacing resolved surfaces. */
final class SplatHistory {
    static final int MEMORY = 20 * 180;
    private static final int PARTIAL = 20 * 12, MOBILE = 30;
    private record Face(BlockPos pos, int normal) {}
    private final LinkedHashMap<Face, Patch> partial = new LinkedHashMap<>();
    private final LinkedHashMap<Face, Patch> resolved = new LinkedHashMap<>();

    static final class Patch {
        final Splat first;
        final List<Vec3> points = new ArrayList<>(8);
        private int exposure, last = -1, born, formedAt = -1, samples, sweepWeight;

        Patch(Splat first) { this.first = first; }

        void add(Splat hit, int tick) {
            // A close wall can take dozens of hits in one sweep. Still require sustained viewing.
            if (last < 0) born = tick;
            if (tick != last) sweepWeight = 0;
            int weight = hit.focused() ? 3 : 1;
            exposure += Math.max(0, weight - sweepWeight);
            sweepWeight = Math.max(weight, sweepWeight);
            last = tick;
            Vec3 p = hit.point();
            if (points.size() < 8 || first.living()) {
                boolean distinct = true;
                for (var previous : points) if (previous.distanceToSqr(p) < 0.001) distinct = false;
                if (distinct) {
                    if (points.size() < 8) points.add(p);
                    else points.set(samples % 8, p);
                    samples++;
                }
            }
            if (formedAt < 0 && formed()) formedAt = tick;
        }

        boolean formed() { return !first.living() && exposure >= 12 && points.size() >= 3; }

        float dotAlpha(int tick) {
            return opacity(tick) * Math.clamp((tick - born + 1) / (first.living() ? 3F : 6F), 0F, 1F);
        }

        float faceAlpha(int tick) {
            return formedAt < 0 ? 0 : opacity(tick) * Math.clamp((tick - formedAt) / 10F, 0F, 1F);
        }

        float opacity(int tick) {
            int lifetime = first.living() ? MOBILE : formed() ? MEMORY : PARTIAL;
            return Math.clamp((last + lifetime - tick) / (lifetime * 0.25F), 0F, 1F);
        }
    }

    void update(List<Splat> hits, int tick) {
        for (var hit : hits) {
            var key = new Face(hit.pos(), hit.normal());
            Patch p = resolved.remove(key);
            if (p == null) p = partial.remove(key);
            if (p == null || p.opacity(tick) <= 0 || p.first.full() != hit.full()) p = new Patch(hit);
            p.add(hit, tick);
            var target = p.formed() ? resolved : partial;
            target.put(key, p);
            if (target.size() > 1536) target.pollFirstEntry();
        }
    }

    void expire(int tick) {
        partial.values().removeIf(p -> p.opacity(tick) <= 0);
        resolved.values().removeIf(p -> p.opacity(tick) <= 0);
    }

    void visit(Consumer<Patch> draw) {
        resolved.values().forEach(draw);
        partial.values().forEach(draw);
    }

    boolean empty() { return partial.isEmpty() && resolved.isEmpty(); }
}
