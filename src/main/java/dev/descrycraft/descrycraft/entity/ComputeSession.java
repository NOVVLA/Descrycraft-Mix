package dev.descrycraft.descrycraft.entity;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.network.ModelView;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Volatile per-flight state. A world reload never restores an armed session. */
@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class ComputeSession {
    public static final double HALF_WIDTH = 0.19, HALF_HEIGHT = 0.17;
    private record Lock(Vec3 point, List<UUID> mobs) {}
    private Lock lock;
    private Vec3 previous;
    private double horizontal = 1.24, vertical = 0.70;
    private int nextRequest;
    private static final ThreadLocal<Mob> REWARD = new ThreadLocal<>();

    public void lens(int fov, double aspect) {
        vertical = Math.tan(Math.toRadians(Math.clamp(fov, 1, 120)) * 0.5);
        horizontal = vertical * Math.clamp(aspect, 0.5, 3.0);
    }

    public static boolean available(ReconDroneEntity drone) {
        return drone.hasModule(DroneModules.MODEL) && !drone.isDestroyed() && !drone.isDetonated()
                && !drone.isCharging() && !drone.isVehicle() && !drone.isRecalling();
    }

    void reset() { lock = null; previous = null; }

    private void clear(ServerPlayer player, int droneId) {
        reset();
        PacketDistributor.sendToPlayer(player, new ModelView(droneId, Vec3.ZERO, List.of()));
    }

    public void toggle(ServerPlayer player, ReconDroneEntity drone) {
        if (!drone.isPilotedBy(player) || !available(drone) || player.isSpectator()
                || !player.isAlive() || drone.tickCount < nextRequest) return;
        nextRequest = drone.tickCount + 5;
        if (lock != null) {
            clear(player, drone.getId());
            return;
        }
        ServerLevel level = player.level();
        Vec3 eye = drone.getEyePosition(), forward = drone.getViewVector(1), up = drone.getUpVector(1);
        Vec3 right = forward.cross(up);
        double roll = Math.toRadians(drone.getRoll());
        var visible = level.getEntitiesOfClass(Mob.class, new AABB(eye, eye).inflate(64), mob -> {
            if (!mob.isAlive() || mob.isInvisibleTo(player) || mob.isSpectator()) return false;
            Vec3 center = mob.getBoundingBox().getCenter(), delta = center.subtract(eye);
            double depth = delta.dot(forward);
            if (depth < 0.15 || delta.lengthSqr() > 64 * 64) return false;
            double x = delta.dot(right), y = delta.dot(up);
            return Math.abs(x * Math.cos(roll) + y * Math.sin(roll)) <= 2 * HALF_WIDTH * horizontal * depth
                    && Math.abs(y * Math.cos(roll) - x * Math.sin(roll)) <= 2 * HALF_HEIGHT * vertical * depth
                    && level.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, drone)).getType() == HitResult.Type.MISS;
        });
        if (visible.isEmpty()) {
            player.sendOverlayMessage(Component.translatable("compute.descrycraft.miss"));
            return;
        }
        visible.sort(Comparator.comparingDouble(m -> m.distanceToSqr(eye)));
        var group = group(visible, drone.hasModule(DroneModules.HIGH_EXPLOSIVE) ? 6 : 20);
        Vec3 point = marker(group);
        if (!clearance(level, drone, point)) {
            player.sendOverlayMessage(Component.translatable("compute.descrycraft.blocked"));
            return;
        }
        lock = new Lock(point, group.stream().map(Mob::getUUID).toList());
        previous = drone.position();
        PacketDistributor.sendToPlayer(player, new ModelView(drone.getId(), point, group.stream().map(Mob::getId).toList()));
    }

    static List<Mob> group(List<Mob> visible, int diameter) {
        // A chain of adjacent mobs is not a cluster: every pair must fit.
        int n = visible.size();
        BitSet[] neighbors = new BitSet[n];
        for (int i = 0; i < n; i++) {
            neighbors[i] = new BitSet(n);
            for (int j = 0; j < i; j++) {
                if (visible.get(i).distanceToSqr(visible.get(j)) <= diameter * diameter) {
                    neighbors[i].set(j);
                    neighbors[j].set(i);
                }
            }
        }
        // Iterative branch and bound. Limit alternatives, never the number of members.
        record Branch(BitSet members, BitSet candidates) {}
        var pending = new ArrayDeque<Branch>();
        BitSet all = new BitSet(n), best = new BitSet(n);
        all.set(0, n);
        pending.push(new Branch(new BitSet(n), all));
        int budget = 16384;
        while (!pending.isEmpty()) {
            var branch = pending.pop();
            var chosen = branch.members();
            var options = branch.candidates();
            while (!options.isEmpty() && chosen.cardinality() + options.cardinality() > best.cardinality()) {
                int i = options.nextSetBit(0);
                options.clear(i);
                if (budget > 0 && !options.isEmpty() && chosen.cardinality() + options.cardinality() > best.cardinality()) {
                    pending.push(new Branch((BitSet) chosen.clone(), (BitSet) options.clone()));
                    budget--;
                }
                chosen.set(i);
                options.and(neighbors[i]);
            }
            if (chosen.cardinality() > best.cardinality()) best = chosen;
        }
        return best.stream().mapToObj(visible::get).toList();
    }

    static Vec3 marker(List<Mob> group) {
        Vec3 mean = Vec3.ZERO;
        for (Mob mob : group) mean = mean.add(mob.position());
        mean = mean.scale(1.0 / group.size()).add(0, 5, 0);
        double x = mean.x, z = mean.z;
        for (int i = 0; i < 8; i++) {
            double sx = 0, sz = 0, sum = 0;
            for (Mob mob : group) {
                double weight = 1 / Math.max(0.05, Math.hypot(mob.getX() - x, mob.getZ() - z));
                sx += weight * mob.getX();
                sz += weight * mob.getZ();
                sum += weight;
            }
            x = sx / sum;
            z = sz / sum;
        }
        return new Vec3(x, mean.y, z);
    }

    static boolean clearance(ServerLevel level, ReconDroneEntity drone, Vec3 point) {
        BlockPos pos = BlockPos.containing(point);
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var box = drone.getBoundingBox().move(point.subtract(drone.position()));
        return level.noBlockCollision(drone, box.expandTowards(0, -4.75, 0));
    }

    boolean tick(ServerLevel level, ReconDroneEntity drone, ServerPlayer pilot) {
        if (lock == null) return false;
        if (pilot == null) { reset(); return false; }
        if (!available(drone)) { clear(pilot, drone.getId()); return false; }
        Vec3 point = lock.point();
        Vec3 now = drone.position();
        AABB goal = new AABB(point, point).inflate(0.8);
        boolean arrived = goal.contains(now) || goal.clip(previous, now).isPresent();
        previous = now;
        if (!arrived) return false;
        if (!clearance(level, drone, point)) {
            clear(pilot, drone.getId());
            pilot.sendOverlayMessage(Component.translatable("compute.descrycraft.blocked"));
            return false;
        }
        var mobs = lock.mobs();
        clear(pilot, drone.getId());
        for (UUID id : mobs) {
            if (level.getEntity(id) instanceof Mob mob && mob.isAlive()) apply(level, drone, pilot, mob);
        }
        if (!drone.isAttackDrone())
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        drone.detonate(level, point, null);
        return true;
    }

    static void apply(ServerLevel level, ReconDroneEntity drone, ServerPlayer pilot, Mob mob) {
        REWARD.set(mob);
        try {
            mob.hurtServer(level, level.damageSources().indirectMagic(drone, pilot), 110);
        } finally {
            REWARD.remove();
        }
    }

    @SubscribeEvent
    public static void reward(LivingExperienceDropEvent event) {
        if (event.getEntity() == REWARD.get() && event.getAttackingPlayer() != null)
            event.setDroppedExperience((int) Math.clamp(3L * event.getDroppedExperience(), 0, Integer.MAX_VALUE));
    }
}
