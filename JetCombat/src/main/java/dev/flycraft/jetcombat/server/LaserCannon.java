package dev.flycraft.jetcombat.server;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.flycraft.jetcombat.JetCombat;
import dev.flycraft.jetcombat.CombatSounds;
import dev.flycraft.jetcombat.network.FireControl;
import dev.flycraft.jetcombat.network.WeaponStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class LaserCannon {
    private static final int TRIGGER_TIMEOUT = 16;
    private static final int BOLT_LIFETIME = 20;
    private static final double BOLT_SPEED = 7.0;
    private static final double VIEW_DISTANCE_SQUARED = 128.0 * 128.0;
    private static final float DAMAGE = 2.0F;

    private static final Map<UUID, Gun> GUNS = new HashMap<>();
    private static final Map<ServerLevel, List<Bolt>> BOLTS = new HashMap<>();

    private LaserCannon() {}

    public static void handleControl(FireControl input, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer pilot)) {
            return;
        }
        Gun gun = GUNS.get(pilot.getUUID());
        if (input.droneId() < 0) {
            if (gun != null) gun.clearLink();
            return;
        }
        ReconDroneEntity drone = controlledJet(pilot, input.droneId());
        if (drone == null) {
            if (gun != null && gun.droneId == input.droneId()) gun.clearLink();
            return;
        }
        if (gun == null) {
            gun = new Gun();
            GUNS.put(pilot.getUUID(), gun);
        }
        gun.level = pilot.level();
        gun.droneId = drone.getId();
        gun.triggerTicks = input.firing() ? TRIGGER_TIMEOUT : 0;
    }

    public static void tickLevel(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        for (ServerPlayer pilot : level.players()) {
            Gun gun = GUNS.get(pilot.getUUID());
            if (gun != null) updateGun(level, pilot, gun);
        }
        List<Bolt> bolts = BOLTS.get(level);
        if (bolts != null) {
            bolts.removeIf(bolt -> !advance(level, bolt));
            if (bolts.isEmpty()) BOLTS.remove(level);
        }
        for (ServerPlayer pilot : level.players()) {
            Gun gun = GUNS.get(pilot.getUUID());
            if (gun != null) gun.sync(pilot);
        }
    }

    public static void unloadLevel(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            BOLTS.remove(level);
            GUNS.values().stream().filter(gun -> gun.level == level).forEach(Gun::clearLink);
        }
    }

    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer pilot) {
            GUNS.remove(pilot.getUUID());
        }
    }

    private static ReconDroneEntity controlledJet(ServerPlayer pilot, int id) {
        if (!pilot.isAlive() || pilot.isSpectator()
                || !(pilot.level().getEntity(id) instanceof ReconDroneEntity drone)) {
            return null;
        }
        return drone.isPilotedBy(pilot) && drone.isOwnedBy(pilot) && drone.jet() && drone.hasBattery()
                && !drone.isDestroyed() && !drone.isDetonated() && !drone.isRecalling() ? drone : null;
    }

    static ReconDroneEntity linkedJet(ServerPlayer pilot) {
        Gun gun = GUNS.get(pilot.getUUID());
        return gun == null || gun.level != pilot.level() || gun.droneId < 0 ? null : controlledJet(pilot, gun.droneId);
    }

    private static void updateGun(ServerLevel level, ServerPlayer pilot, Gun gun) {
        gun.heat.tick();
        if (gun.droneId < 0) {
            return;
        }
        ReconDroneEntity drone = gun.level == level ? controlledJet(pilot, gun.droneId) : null;
        if (drone == null) {
            gun.clearLink();
            return;
        }
        if (gun.triggerTicks <= 0) {
            return;
        }
        gun.triggerTicks--;
        if (gun.heat.tryFire()) {
            Vec3 origin = drone.getBoundingBox().getCenter();
            Vec3 velocity = JetFlightServer.bore(drone).scale(BOLT_SPEED);
            BOLTS.computeIfAbsent(level, unused -> new ArrayList<>()).add(new Bolt(pilot, drone, origin, velocity));
            gun.fired = true;
            level.playSound(pilot, drone.blockPosition(), CombatSounds.FIRE.get(), SoundSource.PLAYERS, 0.65F, 1.0F);
        }
    }

    private static boolean advance(ServerLevel level, Bolt bolt) {
        if (bolt.pilot.isRemoved() || !bolt.pilot.isAlive() || bolt.pilot.isSpectator() || bolt.pilot.level() != level) {
            return false;
        }
        Vec3 from = bolt.position;
        Vec3 to = from.add(bolt.velocity);
        BlockPos fromBlock = BlockPos.containing(from);
        BlockPos toBlock = BlockPos.containing(to);
        if (!level.isInWorldBounds(toBlock) || !level.getWorldBorder().isWithinBounds(toBlock)
                || !level.hasChunksAt(fromBlock, toBlock)) {
            return false;
        }
        var block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, bolt.source));
        Vec3 wall = block.getLocation();
        Vec3 stop = wall;
        double maxDistance = from.distanceToSqr(stop);
        ReconDroneEntity target = null;
        for (var drone : level.getEntitiesOfClass(ReconDroneEntity.class, new AABB(from, wall).inflate(0.12),
                candidate -> canHit(bolt, candidate))) {
            AABB box = drone.getBoundingBox().inflate(0.12);
            Vec3 contact = box.contains(from) ? from : box.clip(from, wall).orElse(null);
            if (contact != null && from.distanceToSqr(contact) < maxDistance) {
                stop = contact;
                maxDistance = from.distanceToSqr(contact);
                target = drone;
            }
        }
        TrainingDrone practice = PracticeRange.targetFor(bolt.pilot);
        if (practice != null && practice.level() == level) {
            Vec3 contact = trainingContact(practice, from, wall, BOLT_SPEED);
            if (contact != null && from.distanceToSqr(contact) < maxDistance) {
                stop = contact;
                target = practice;
            }
        }
        Vec3 segment = stop.subtract(from);
        if (bolt.ticks == BOLT_LIFETIME && segment.lengthSqr() > 2.25) {
            from = from.add(segment.normalize().scale(1.5));
        }
        showSegment(level, from, stop);
        if (target != null) {
            boolean hit = target instanceof TrainingDrone practiceTarget
                    ? PracticeRange.hit(bolt.pilot, practiceTarget)
                    : target.hurtServer(level, level.damageSources().indirectMagic(bolt.source, bolt.pilot), DAMAGE);
            if (hit) {
                Gun gun = GUNS.get(bolt.pilot.getUUID());
                if (gun != null && gun.level == level && gun.droneId == bolt.source.getId()) gun.hit = true;
            }
        }
        if (target != null || block.getType() != HitResult.Type.MISS) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, stop.x, stop.y, stop.z, 2, .08, .08, .08, .08);
            return false;
        }
        bolt.position = to;
        return --bolt.ticks > 0;
    }

    private static Vec3 trainingContact(TrainingDrone target, Vec3 from, Vec3 wall, double fullDistance) {
        Vec3 movement = target.courseStep();
        AABB old = target.getBoundingBox().move(movement.reverse()).inflate(0.12);
        if (old.contains(from)) return from;
        double wallFraction = from.distanceTo(wall) / fullDistance;
        Vec3 relativeEnd = wall.subtract(movement.scale(wallFraction));
        return old.clip(from, relativeEnd)
                .map(hit -> from.lerp(wall, from.distanceTo(hit) / from.distanceTo(relativeEnd))).orElse(null);
    }

    private static boolean canHit(Bolt bolt, ReconDroneEntity target) {
        if (bolt.source == target || target.isDestroyed() || target.isDetonated()) {
            return false;
        }
        ServerPlayer opponent = target.getPilot();
        return opponent != null && opponent != bolt.pilot && target.jet() && target.isOwnedBy(opponent)
                && opponent.isAlive() && !opponent.isSpectator() && bolt.pilot.canHarmPlayer(opponent);
    }

    private static void showSegment(ServerLevel level, Vec3 start, Vec3 end) {
        Vec3 motion = end.subtract(start);
        if (motion.lengthSqr() < 1.0e-6) return;
        var packet = new ClientboundLevelParticlesPacket(JetCombat.BOLT.get(), true, false,
                start.x, start.y, start.z, (float) motion.x, (float) motion.y, (float) motion.z, 1.0F, 0);
        for (ServerPlayer viewer : level.players()) {
            Gun view = GUNS.get(viewer.getUUID());
            if (viewer.distanceToSqr(start) <= VIEW_DISTANCE_SQUARED
                    || (view != null && view.level == level && view.droneId >= 0
                        && level.getEntity(view.droneId) instanceof ReconDroneEntity drone
                        && drone.distanceToSqr(start) <= VIEW_DISTANCE_SQUARED)) {
                viewer.connection.send(packet);
            }
        }
    }

    private static final class Gun {
        private final CannonHeat heat = new CannonHeat();
        private ServerLevel level;
        private int droneId = -1;
        private int triggerTicks;
        private boolean fired;
        private boolean hit;
        private WeaponStatus lastStatus;

        private void clearLink() {
            level = null;
            droneId = -1;
            triggerTicks = 0;
            fired = false;
            hit = false;
        }

        private void sync(ServerPlayer pilot) {
            if (droneId < 0 && lastStatus == null) return;
            var status = new WeaponStatus(droneId, heat.value(), heat.overheated(), false, false);
            if (fired || hit || !status.equals(lastStatus)) {
                PacketDistributor.sendToPlayer(pilot, fired || hit
                        ? new WeaponStatus(droneId, heat.value(), heat.overheated(), fired, hit) : status);
            }
            lastStatus = droneId < 0 ? null : status;
            fired = false;
            hit = false;
        }
    }

    private static final class Bolt {
        private final ServerPlayer pilot;
        private final ReconDroneEntity source;
        private final Vec3 velocity;
        private Vec3 position;
        private int ticks = BOLT_LIFETIME;

        private Bolt(ServerPlayer pilot, ReconDroneEntity source, Vec3 position, Vec3 velocity) {
            this.pilot = pilot;
            this.source = source;
            this.position = position;
            this.velocity = velocity;
        }
    }
}
