package dev.descrycraft.descrycraft.entity;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class RackFlight {
    private final List<Vec3> route;
    private int index;

    private RackFlight(List<Vec3> route) { this.route = route; }

    static RackFlight plan(ServerLevel level, ReconDroneEntity drone, Vec3 mark) {
        var random = level.getRandom();
        Vec3 start = drone.position();
        for (int i = 0; i < 10; i++) {
            double a = random.nextDouble() * Math.TAU, r = i == 9 ? 0 : 19.5 * Math.sqrt(random.nextDouble());
            Vec3 center = mark.add(r * Math.cos(a), 0, r * Math.sin(a));
            Vec3 above = center.add(0, 5, 0);
            if (!level.hasChunkAt(BlockPos.containing(above))) continue;
            var floor = level.clip(new ClipContext(above, center.add(0,-10,0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, drone));
            Vec3 goal = floor.getType() == HitResult.Type.MISS ? center : floor.getLocation().add(0,0.06,0);
            for (int rise : new int[]{5, 14, 30}) {
                double y = Math.max(start.y, goal.y) + rise;
                if (y + 1 > level.getMaxY()) continue;
                Vec3 up = new Vec3(start.x, y, start.z), over = new Vec3(goal.x, y, goal.z);
                if (clear(level, drone, start, up) && clear(level, drone, up, over)
                        && clear(level, drone, over, goal)) return new RackFlight(List.of(up, over, goal));
            }
        }
        return null;
    }

    private static boolean clear(ServerLevel level, ReconDroneEntity drone, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        int steps = Math.max(1, (int) Math.ceil(d.length() / 3));
        Vec3 part = d.scale(1.0 / steps);
        var box = drone.getBoundingBox().move(from.subtract(drone.position())).expandTowards(part);
        for (int i = 0; i < steps; i++, box = box.move(part)) {
            if (!level.getWorldBorder().isWithinBounds(box)
                    || !level.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),
                            BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                    || !level.isPositionEntityTicking(BlockPos.containing(box.getCenter()))
                    || !level.noBlockCollision(drone, box)) return false;
        }
        return true;
    }

    boolean tick(ServerLevel level, ReconDroneEntity drone) {
        if (!drone.jet() || drone.isPiloted() || drone.isVehicle() || drone.isRecalling()) return false;
        Vec3 before = drone.position();
        Vec3 delta = route.get(index).subtract(before);
        Vec3 direction = delta.normalize();
        if (direction.horizontalDistanceSqr() > 0.001) drone.setYRot(ReconDroneEntity.yawOf(direction));
        drone.setXRot(ReconDroneEntity.pitchOf(direction));
        drone.flyJet(level, delta.length() > drone.flightSpeed() ? direction.scale(drone.flightSpeed()) : delta, 10);
        if (drone.isDetonated() || drone.isRemoved()) return false;
        if (drone.distanceToSqr(route.get(index)) < 0.001) {
            if (++index == route.size()) {
                drone.detonate(level, drone.position(), null);
                return false;
            }
        } else if (before.distanceToSqr(drone.position()) < 0.000001) return false;
        return true;
    }
}
