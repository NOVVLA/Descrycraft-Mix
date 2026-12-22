package dev.descrycraft.descrycraft.entity;

import dev.descrycraft.descrycraft.network.GogglePayload.Splat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Recent observed planes only. No unseen terrain or pathfinding world queries. */
public final class ScanNavigation {
    public static final int LIFETIME = 20 * 180;
    private record Face(BlockPos pos, int normal) {}
    private static final class Surface {
        int exposure, cells, sweeps, lastPass = -1, passWeight;
        long last;
        double minU = 1, maxU, minV = 1, maxV;
        Vec3 point;
        Surface(Vec3 point) { this.point = point; }
    }
    private final LinkedHashMap<Face, Surface> surfaces = new LinkedHashMap<>();
    private int pass;
    private Vec3 detour = Vec3.ZERO;
    private List<AABB> remote = List.of();
    private long remoteTick;

    public void clear() { surfaces.clear(); remote = List.of(); detour = Vec3.ZERO; }

    public void receive(List<AABB> planes, long tick) { remote = List.copyOf(planes); remoteTick = tick; }

    public void observe(List<Splat> hits, long tick) {
        int sweep = pass++;
        surfaces.values().removeIf(s -> tick - s.last >= LIFETIME);
        for (var hit : hits) {
            if (hit.living() || !hit.solid()) continue;
            var key = new Face(hit.pos(), hit.normal());
            var surface = surfaces.remove(key);
            if (surface == null || tick - surface.last >= LIFETIME) surface = new Surface(hit.point());
            Vec3 local = hit.point().subtract(Vec3.atLowerCornerOf(hit.pos()));
            var axis = Direction.from3DDataValue(hit.normal()).getAxis();
            double u = axis == Direction.Axis.X ? local.z : local.x;
            double v = axis == Direction.Axis.Y ? local.z : local.y;
            surface.minU = Math.min(surface.minU, u);
            surface.maxU = Math.max(surface.maxU, u);
            surface.minV = Math.min(surface.minV, v);
            surface.maxV = Math.max(surface.maxV, v);
            surface.cells |= 1 << (Math.clamp((int) (u * 4), 0, 3) + 4 * Math.clamp((int) (v * 4), 0, 3));
            if (surface.lastPass != sweep) {
                surface.passWeight = 0;
                surface.sweeps++;
                surface.lastPass = sweep;
            }
            // Near-field rays arrive first. Count only the strongest return per face per sweep.
            int weight = hit.focused() ? 3 : 1;
            if (weight > surface.passWeight) {
                surface.exposure += weight - surface.passWeight;
                surface.passWeight = weight;
            }
            surface.last = tick;
            surfaces.put(key, surface);
            if (surfaces.size() > 4096) surfaces.pollFirstEntry();
        }
    }

    public List<AABB> planes(long tick) {
        if (!remote.isEmpty()) return tick - remoteTick < 20 ? remote : List.of();
        var result = new ArrayList<AABB>();
        for (var entry : surfaces.entrySet()) {
            var s = entry.getValue();
            if (tick - s.last >= LIFETIME || s.exposure < 12 || s.sweeps < 4
                    || Integer.bitCount(s.cells) < 6 || s.maxU - s.minU < .35 || s.maxV - s.minV < .35) continue;
            var p = entry.getKey().pos();
            double a = s.minU, b = s.maxU, c = s.minV, d = s.maxV;
            result.add(switch (Direction.from3DDataValue(entry.getKey().normal()).getAxis()) {
                case X -> new AABB(s.point.x - .025, p.getY()+c, p.getZ()+a, s.point.x + .025, p.getY()+d, p.getZ()+b);
                case Y -> new AABB(p.getX()+a, s.point.y - .025, p.getZ()+c, p.getX()+b, s.point.y + .025, p.getZ()+d);
                case Z -> new AABB(p.getX()+a, p.getY()+c, s.point.z - .025, p.getX()+b, p.getY()+d, s.point.z + .025);
            });
        }
        return result;
    }

    private static double clearance(Vec3 from, Vec3 delta, List<AABB> obstacles) {
        double fraction = 1;
        for (var box : obstacles) {
            // A sweep may resolve while the drone is in the margin. Only allow motion
            // along or out of the nearest face, even if the lookahead clears the far side.
            if (from.x >= box.minX && from.x <= box.maxX && from.y >= box.minY && from.y <= box.maxY
                    && from.z >= box.minZ && from.z <= box.maxZ) {
                double x = Math.min(from.x - box.minX, box.maxX - from.x);
                double y = Math.min(from.y - box.minY, box.maxY - from.y);
                double z = Math.min(from.z - box.minZ, box.maxZ - from.z);
                double nearest = Math.min(x, Math.min(y, z));
                if ((x == nearest && delta.x * (from.x - box.getCenter().x) < 0)
                        || (y == nearest && delta.y * (from.y - box.getCenter().y) < 0)
                        || (z == nearest && delta.z * (from.z - box.getCenter().z) < 0)) return 0;
                continue;
            }
            var hit = box.clip(from, from.add(delta));
            if (hit.isPresent()) fraction = Math.min(fraction,
                    Math.sqrt(from.distanceToSqr(hit.get()) / Math.max(1e-12, delta.lengthSqr())));
        }
        return fraction;
    }

    public Vec3 steer(ReconDroneEntity drone, Vec3 motion, long tick) {
        if (motion.lengthSqr() < 1e-10) { detour = Vec3.ZERO; return motion; }
        double speed = motion.length(), horizon = drone.jet() ? 14 : drone.isVehicle() ? 16 : 10;
        var position = drone.position();
        var body = drone.getBoundingBox();
        var obstacles = new ArrayList<AABB>();
        for (var plane : planes(tick)) {
            if (!plane.inflate(speed * horizon + 4).contains(position)) continue;
            // Minkowski expansion includes the hanging player and a small braking margin.
            obstacles.add(new AABB(plane.minX - body.getXsize()/2 - .18,
                    plane.minY - body.getYsize() - .18, plane.minZ - body.getZsize()/2 - .18,
                    plane.maxX + body.getXsize()/2 + .18,
                    plane.maxY + (drone.isVehicle() ? 2.05 : 0) + .18, plane.maxZ + body.getZsize()/2 + .18));
        }
        Vec3 look = motion.scale(horizon);
        double free = clearance(position, look, obstacles);
        if (free >= 1) { detour = Vec3.ZERO; return motion; }
        Vec3 forward = motion.normalize();
        Vec3 side = forward.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < .01) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 best = Vec3.ZERO;
        double score = -Double.MAX_VALUE;
        for (Vec3 offset : List.of(side, side.scale(-1), new Vec3(0,1,0), new Vec3(0,-1,0),
                side.add(0,1,0), side.scale(-1).add(0,1,0))) {
            for (double turn : new double[]{.65, 1.5, 3}) {
                Vec3 candidate = forward.add(offset.scale(turn)).normalize();
                if (clearance(position, candidate.scale(speed * horizon), obstacles) < 1) continue;
                double rank = candidate.dot(forward) + candidate.dot(detour) * .35 - Math.max(0, -candidate.y) * .1;
                if (rank > score) { score = rank; best = candidate; }
            }
        }
        if (best.lengthSqr() == 0) {
            detour = Vec3.ZERO;
            return motion.scale(Math.clamp((free * speed * horizon - .15) / (speed * horizon), 0, .65));
        }
        detour = best;
        // Turn and brake before the plane, preserving the ordinary speed ceiling.
        return best.scale(speed * Math.clamp(free + .25, .3, 1));
    }
}
