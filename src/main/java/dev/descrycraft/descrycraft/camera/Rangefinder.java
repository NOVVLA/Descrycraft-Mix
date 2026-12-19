package dev.descrycraft.descrycraft.camera;

import dev.descrycraft.descrycraft.camera.Photograph.Basis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Rectify parallel views on a common plane. Coordinates are fractions, bottom left = (0,0). */
public final class Rangefinder {
    public static final int RANGE = 192;
    private static final double PLANE = 64;
    private final Basis basis;
    private final Vec3 center;
    private final double aspect;
    private final List<Strip> strips = new ArrayList<>();

    public record Strip(Vec3 eye, double left, double right, double scale, double scaleY, double shiftX, double shiftY) {
        double x(double u) { return (u - .5) * scale + shiftX; }
        double y(double v) { return (v - .5) * scaleY + shiftY; }
    }

    public Rangefinder(List<BlockPos> lenses, Direction front, double aspect) {
        this.aspect = aspect;
        basis = Basis.of(front);
        var eyes = lenses.stream().map(p -> Vec3.atCenterOf(p).add(basis.forward().scale(.53))).toList();
        center = eyes.getFirst().lerp(eyes.getLast(), .5);
        double halfWidth = Double.POSITIVE_INFINITY, halfHeight = Double.POSITIVE_INFINITY;
        // Only use rows shared by every lens and trim the outer edges to the available field.
        for (int i = 0; i < eyes.size(); i++) {
            Vec3 offset = basis.local(eyes.get(i).subtract(center));
            double depth = PLANE - offset.z;
            halfHeight = Math.min(halfHeight, depth * .5 - Math.abs(offset.y));
            if (i == 0 || i == eyes.size() - 1)
                halfWidth = Math.min(halfWidth, depth * aspect * .5 + Math.abs(offset.x));
        }
        double width = 2 * halfWidth;
        double left = 0;
        for (int i = 0; i < eyes.size(); i++) {
            var eye = eyes.get(i);
            Vec3 offset = basis.local(eye.subtract(center));
            double right = 1;
            if (i + 1 < eyes.size()) {
                double seam = eye.lerp(eyes.get(i + 1), .5).subtract(center).dot(basis.right());
                right = .5 + (seam + PLANE * aspect * ((i + 1.0) / eyes.size() - .5)) / width;
            }
            double depth = PLANE - offset.z;
            strips.add(new Strip(eye, left, right, width / (aspect * depth), 2 * halfHeight / depth,
                    -offset.x / (aspect * depth), -offset.y / depth));
            left = right;
        }
    }

    public Strip strip(int index) { return strips.get(index); }

    public record Reading(double meters, double uncertainty, double baseline, int maxZoom, int views) {}

    private record Coverage(int count, double widest, double closest) {
        int zoom() { return widest == 0 ? 1 : 2 + (int) Math.round(6 * Math.exp(-Math.max(0, closest - 2) / 12)); }
        double thermalRange() { return widest == 0 ? 48 : 48 + 18 * zoom(); }
    }

    private static HitResult trace(Level level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL,
                ClipContext.Fluid.SOURCE_ONLY, CollisionContext.empty()));
    }

    private Coverage coverage(Level level, Vec3 target) {
        int count = 0;
        double first = 0, last = 0, closest = Double.POSITIVE_INFINITY;
        for (var strip : strips) {
            Vec3 delta = target.subtract(strip.eye);
            Vec3 p = basis.local(delta);
            if (p.z <= 0 || Math.abs(p.x) > p.z * aspect * .5 || Math.abs(p.y) > p.z * .5) continue;
            var a = BlockPos.containing(strip.eye);
            var b = BlockPos.containing(target);
            if (!level.hasChunksAt(BlockPos.min(a, b), BlockPos.max(a, b))) continue;
            // Stop just before the measured surface, so it doesn't occlude itself.
            if (trace(level, strip.eye, target.subtract(delta.normalize().scale(.001))).getType() != HitResult.Type.MISS) continue;
            double x = -p.x;
            if (count == 0) first = x;
            else if (x > last) closest = Math.min(closest, x - last);
            last = x;
            count++;
        }
        return new Coverage(count, last - first, closest);
    }

    public boolean warm(Level level, Vec3 target) {
        double distance = center.distanceTo(target);
        return distance <= 48 || (distance <= RANGE && distance <= coverage(level, target).thermalRange());
    }

    public record Aim(int lens, Vec3 hit) {}

    static Vec3 trace(Level level, Entity observer, Vec3 eye, Vec3 ray, double length) {
        var block = trace(level, eye, eye.add(ray.scale(length)));
        var entity = ProjectileUtil.getEntityHitResult(level, observer, eye, block.getLocation(),
                new AABB(eye, block.getLocation()).inflate(1),
                e -> e.isAlive() && !e.isInvisible() && !e.isSpectator() && e.isPickable(), 0F);
        if (entity != null) return entity.getLocation();
        return block.getType() == HitResult.Type.MISS ? null : block.getLocation();
    }

    public Aim pick(Level level, Entity observer, double u, double v) {
        for (int i = 0; i < strips.size(); i++) {
            var strip = strips.get(i);
            if (u < strip.left || u >= strip.right) continue;
            double x = strip.x(u), y = strip.y(v);
            if (Math.abs(x) > .5 || Math.abs(y) > .5) return null;
            Vec3 ray = basis.forward().add(basis.right().scale(x * aspect)).add(basis.up().scale(y)).normalize();
            Vec3 hit = trace(level, observer, strip.eye, ray, RANGE);
            return hit == null ? null : new Aim(i, hit);
        }
        return null;
    }

    public Reading measure(Level level, Entity observer, double u, double v) {
        var aim = pick(level, observer, u, v);
        if (aim == null) return null;
        var hit = aim.hit();
        var visible = coverage(level, hit);
        if (visible.count == 0) return null;
        double distance = center.distanceTo(hit);
        if (distance > RANGE) return null;
        // Half a disparity sample on a 1024-line sensor; never expose exact ray depth.
        double error = visible.widest > 0 ? Math.max(.1, distance * distance / (2048 * visible.widest))
                : Math.max(1, distance * .15);
        error = Math.ceil(error * 10) / 10;
        return new Reading(Math.round(distance / error) * error, error, visible.widest, visible.zoom(), visible.count);
    }
}
