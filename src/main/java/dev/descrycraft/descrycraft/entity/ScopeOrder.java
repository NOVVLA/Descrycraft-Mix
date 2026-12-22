package dev.descrycraft.descrycraft.entity;

import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.network.DroneActionPayload;
import dev.descrycraft.descrycraft.server.Decoy;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Short-lived commands for a deployed Minecraft entity. Never saved to the drone item. */
record ScopeOrder(BlockPos block, int action, long end) {
    boolean lure() { return action == DroneActionPayload.ACTION_LURE; }

    boolean available(ReconDroneEntity drone, ServerPlayer player) {
        return player.isAlive() && drone.linkable(player) && !drone.isPiloted() && !drone.isVehicle()
                && drone.hasBattery() && player.level().hasChunkAt(block)
                && player.level().getWorldBorder().isWithinBounds(block)
                && player.distanceToSqr(Vec3.atCenterOf(block)) <= drone.linkRange() * drone.linkRange()
                && switch (action) {
                    case DroneActionPayload.ACTION_SCOUT -> !drone.isAttackDrone();
                    case DroneActionPayload.ACTION_LURE -> drone.hasModule(DroneModules.LURE);
                    case DroneActionPayload.ACTION_IMPACT -> drone.isAttackDrone();
                    default -> false;
                };
    }

    boolean tick(ServerLevel level, ReconDroneEntity drone, ServerPlayer owner) {
        if (level.getGameTime() >= end || !available(drone, owner)) return false;
        boolean impact = action == DroneActionPayload.ACTION_IMPACT;
        Vec3 point = Vec3.atCenterOf(block);
        Vec3 goal = impact ? point : point.add(0, lure() ? 1.5 : 3, 0);
        if (lure()) Decoy.pulse(level, drone);
        Vec3 look = point.subtract(drone.position()).normalize();
        if (look.horizontalDistanceSqr() > 0.0001) drone.setYRot(ReconDroneEntity.yawOf(look));
        drone.setXRot(ReconDroneEntity.pitchOf(look));
        Vec3 delta = goal.subtract(drone.position());
        if (!impact && delta.lengthSqr() < 0.01) {
            drone.setDeltaMovement(Vec3.ZERO);
            return true;
        }
        // Rise out of a trench before moving across the map. Do not load chunks for an order.
        if (delta.y > 0.25 && delta.horizontalDistanceSqr() > 1) delta = new Vec3(0, delta.y, 0);
        Vec3 step = delta.length() > drone.flightSpeed() ? delta.normalize().scale(drone.flightSpeed()) : delta;
        AABB swept = drone.getBoundingBox().expandTowards(step);
        if (!level.hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))
                || !level.isPositionEntityTicking(BlockPos.containing(drone.position().add(step)))
                || !level.getWorldBorder().isWithinBounds(swept)) return blocked(owner);
        Vec3 before = drone.position();
        if (drone.jet()) {
            int power = Math.clamp((int) Math.ceil(10 * step.length() / drone.flightSpeed()), 1, 10);
            drone.flyJet(level, step, power);
            if (drone.isDestroyed() || drone.isDetonated()) return false;
        } else {
            step = drone.clipSling(drone.avoidScannedTerrain(step));
            drone.setDeltaMovement(step);
            drone.move(MoverType.SELF, step);
        }
        if (impact && drone.getBoundingBox().inflate(0.001).intersects(new AABB(block))) {
            if (level.getBlockState(block).isAir()) return blocked(owner);
            drone.detonate(level, drone.position(), block);
            return false;
        }
        if (before.distanceToSqr(drone.position()) <= 1.0E-6) return blocked(owner);
        return true;
    }

    private static boolean blocked(ServerPlayer owner) {
        owner.sendOverlayMessage(Component.translatable("scope.descrycraft.blocked"));
        return false;
    }
}
