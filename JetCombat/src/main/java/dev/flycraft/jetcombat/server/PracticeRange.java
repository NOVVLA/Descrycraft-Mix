package dev.flycraft.jetcombat.server;

import dev.flycraft.jetcombat.JetCombat;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PracticeRange {
    static final int HITS_TO_CLEAR = 5;
    private static final int LAP_TICKS = 130;
    private static final int SESSION_TICKS = 2400;
    private static final int TOGGLE_DELAY = 20;
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, Long> LAST_TOGGLE = new HashMap<>();

    private PracticeRange() {}

    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("jetcombat")
                .then(Commands.literal("practice").executes(ctx -> toggle(ctx.getSource().getPlayerOrException()))));
    }

    private static int toggle(ServerPlayer pilot) {
        UUID id = pilot.getUUID();
        long now = pilot.level().getServer().overworld().getGameTime();
        if (now - LAST_TOGGLE.getOrDefault(id, (long) -TOGGLE_DELAY) < TOGGLE_DELAY) return 0;
        LAST_TOGGLE.put(id, now);
        Session existing = SESSIONS.remove(id);
        if (existing != null) {
            existing.target.discard();
            message(pilot, "stopped");
            return 1;
        }
        var source = LaserCannon.linkedJet(pilot);
        if (source == null) {
            message(pilot, "need_jet");
            return 0;
        }
        Vec3 forward = Vec3.directionFromRotation(0, source.getYRot());
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        Vec3 center = source.position().add(forward.scale(28)).add(0, 3, 0);
        ServerLevel level = pilot.level();
        TrainingDrone target = JetCombat.TRAINING_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        if (target == null) return 0;
        Session session = new Session(pilot, target, center, forward, side);
        Vec3 start = position(session, 0);
        target.setPos(start);
        target.setCustomName(Component.translatable("entity.jetcombat.training_drone"));
        target.setCustomNameVisible(true);
        if (!courseClear(level, session, start, start) || !level.addFreshEntity(target)) {
            message(pilot, "blocked");
            return 0;
        }
        SESSIONS.put(id, session);
        message(pilot, "started", HITS_TO_CLEAR);
        return 1;
    }

    static boolean hit(ServerPlayer pilot, TrainingDrone target) {
        Session session = SESSIONS.get(pilot.getUUID());
        if (session == null || session.target != target || target.isRemoved()) return false;
        int hits = target.recordHit();
        message(pilot, hits < HITS_TO_CLEAR ? "progress" : "complete", hits, HITS_TO_CLEAR);
        if (hits >= HITS_TO_CLEAR) {
            target.discard();
            SESSIONS.remove(pilot.getUUID());
        }
        return true;
    }

    static TrainingDrone targetFor(ServerPlayer pilot) {
        Session session = SESSIONS.get(pilot.getUUID());
        return session == null || session.target.isRemoved() ? null : session.target;
    }

    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var entries = SESSIONS.values().iterator();
        while (entries.hasNext()) {
            Session session = entries.next();
            if (session.target.level() != level) continue;
            if (!advance(level, session)) {
                session.target.discard();
                entries.remove();
            }
        }
    }

    private static boolean advance(ServerLevel level, Session session) {
        var target = session.target;
        var source = LaserCannon.linkedJet(session.pilot);
        if (target.isRemoved() || source == null || source.level() != level) return false;
        if (source.distanceToSqr(target) > 224.0 * 224 || session.tick >= SESSION_TICKS) {
            message(session.pilot, "expired");
            return false;
        }
        Vec3 from = target.position();
        Vec3 to = position(session, ++session.tick);
        if (!courseClear(level, session, from, to)) {
            message(session.pilot, "blocked");
            return false;
        }
        Vec3 step = to.subtract(from);
        target.courseStep(step);
        target.setPos(to);
        target.setYRot((float) Math.toDegrees(Math.atan2(-step.x, step.z)));
        target.setXRot((float) -Math.toDegrees(Math.atan2(step.y, step.horizontalDistance())));
        return true;
    }

    private static Vec3 position(Session session, int tick) {
        double phase = 2 * Math.PI * tick / LAP_TICKS;
        return session.center.add(session.side.scale(14 * Math.sin(phase)))
                .add(session.forward.scale(-7 * Math.cos(phase))).add(0, 2 * Math.sin(2 * phase), 0);
    }

    private static boolean courseClear(ServerLevel level, Session session, Vec3 from, Vec3 to) {
        var box = session.target.getBoundingBox().expandTowards(to.subtract(from));
        BlockPos end = BlockPos.containing(to);
        return level.isInWorldBounds(end) && level.getWorldBorder().isWithinBounds(box)
                && level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                && !level.getBlockCollisions(session.target, box).iterator().hasNext();
    }

    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_TOGGLE.remove(id);
        Session session = SESSIONS.remove(id);
        if (session != null) session.target.discard();
    }

    public static void unload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        SESSIONS.values().removeIf(session -> session.target.level() == level);
        if (level == level.getServer().overworld()) LAST_TOGGLE.clear();
    }

    private static void message(ServerPlayer pilot, String key, Object... args) {
        pilot.sendSystemMessage(Component.translatable("practice.jetcombat." + key, args), true);
    }

    private static final class Session {
        private final ServerPlayer pilot;
        private final TrainingDrone target;
        private final Vec3 center;
        private final Vec3 forward;
        private final Vec3 side;
        private int tick;

        private Session(ServerPlayer pilot, TrainingDrone target, Vec3 center, Vec3 forward, Vec3 side) {
            this.pilot = pilot;
            this.target = target;
            this.center = center;
            this.forward = forward;
            this.side = side;
        }
    }
}
