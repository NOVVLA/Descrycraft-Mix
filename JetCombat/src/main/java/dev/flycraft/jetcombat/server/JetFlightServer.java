package dev.flycraft.jetcombat.server;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.flycraft.jetcombat.flight.JetDynamics;
import dev.flycraft.jetcombat.network.FlightInput;
import dev.flycraft.jetcombat.network.FlightSnapshot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.HashMap;
import java.util.Map;

public final class JetFlightServer {
    private static final int INPUT_TIMEOUT = 12;
    private static final Map<ReconDroneEntity, Session> SESSIONS = new HashMap<>();

    private JetFlightServer() {}

    public static void receive(FlightInput input, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer pilot)
                || !(pilot.level().getEntity(input.droneId()) instanceof ReconDroneEntity drone)
                || !eligible(drone, pilot)) return;
        Session session = SESSIONS.get(drone);
        if (!input.enabled()) {
            if (session != null && session.pilot == pilot) {
                SESSIONS.remove(drone);
                stop(drone, session);
            }
            return;
        }
        double length = input.aim().lengthSqr();
        if (!Double.isFinite(length) || length < 0.5 || length > 1.5
                || Math.abs(input.roll()) > 1 || Math.abs(input.rudder()) > 1) return;
        if (session == null || session.pilot != pilot) {
            var attitude = new Quaterniond().rotationYXZ(Math.toRadians(180 - drone.getYRot()),
                    Math.toRadians(-drone.getXRot()), 0);
            Vec3 initialVelocity = drone.getViewVector(1).scale(drone.flightSpeed() * drone.throttle() * 2.0);
            session = new Session(pilot, new JetDynamics(attitude, vector(initialVelocity), drone.throttle() / 10.0));
            SESSIONS.put(drone, session);
        }
        session.received = pilot.level().getGameTime();
        session.aim = vector(input.aim()).normalize();
        session.roll = input.roll();
        session.rudder = input.rudder();
        session.vectoring = input.vectoring();
    }

    public static boolean active(ReconDroneEntity drone) {
        Session session = SESSIONS.get(drone);
        return session != null && eligible(drone, session.pilot)
                && drone.level().getGameTime() - session.received <= INPUT_TIMEOUT;
    }

    private static boolean eligible(ReconDroneEntity drone, ServerPlayer pilot) {
        return pilot.isAlive() && !pilot.isSpectator() && !drone.isRemoved() && drone.level() == pilot.level()
                && drone.isPilotedBy(pilot) && drone.isOwnedBy(pilot) && drone.jet() && drone.hasBattery()
                && !drone.isRecalling() && !drone.isDestroyed() && !drone.isDetonated() && !drone.isCharging();
    }

    public static Vec3 replaceTarget(ReconDroneEntity drone, Vec3 original) {
        if (!active(drone)) return original;
        Session session = SESSIONS.get(drone);
        session.requested = convert(session.airframe.step(new JetDynamics.Input(
                session.aim, session.roll, session.rudder, drone.throttle() / 10.0, session.vectoring),
                Math.max(30, drone.flightSpeed() / JetDynamics.TICK)));
        Vec3 forward = convert(session.airframe.attitude().transform(new Vector3d(0, 0, -1)));
        if (forward.horizontalDistanceSqr() > 1.0e-8) {
            drone.setYRot((float) Math.toDegrees(Math.atan2(-forward.x, forward.z)));
        }
        drone.setXRot((float) -Math.toDegrees(Math.asin(Math.clamp(forward.y, -1, 1))));
        return drone.position().add(session.requested);
    }

    public static void moved(ReconDroneEntity drone, Vec3 displacement) {
        Session session = SESSIONS.get(drone);
        if (session == null || session.requested == null) return;
        if (session.requested.distanceToSqr(displacement) > 1.0e-8) {
            session.airframe.constrainMovement(vector(displacement));
        }
        session.requested = null;
        if (active(drone)) {
            send(drone, session, new FlightSnapshot(drone.getId(), drone.tickCount, true,
                    new Quaternionf(session.airframe.attitude()), convert(session.airframe.velocity())));
        }
    }

    public static Vec3 bore(ReconDroneEntity drone) {
        return active(drone) ? convert(SESSIONS.get(drone).airframe.attitude().transform(new Vector3d(0, 0, -1)))
                : drone.getViewVector(1);
    }

    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var entries = SESSIONS.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            if (entry.getKey().level() == level && !active(entry.getKey())) {
                stop(entry.getKey(), entry.getValue());
                entries.remove();
            }
        }
    }

    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            SESSIONS.keySet().removeIf(drone -> drone.level() == level);
        }
    }

    private static void stop(ReconDroneEntity drone, Session session) {
        send(drone, session, new FlightSnapshot(drone.getId(), drone.tickCount, false, new Quaternionf(), Vec3.ZERO));
    }

    private static void send(ReconDroneEntity drone, Session session, FlightSnapshot snapshot) {
        if (!drone.isRemoved()) PacketDistributor.sendToPlayersTrackingEntity(drone, snapshot);
        if (session.pilot.level() == drone.level() && !session.pilot.isRemoved()) {
            PacketDistributor.sendToPlayer(session.pilot, snapshot);
        }
    }

    private static Vector3d vector(Vec3 value) { return new Vector3d(value.x, value.y, value.z); }
    private static Vec3 convert(Vector3dc value) { return new Vec3(value.x(), value.y(), value.z()); }

    private static final class Session {
        private final ServerPlayer pilot;
        private final JetDynamics airframe;
        private long received;
        private Vector3d aim;
        private byte roll;
        private byte rudder;
        private boolean vectoring;
        private Vec3 requested;

        private Session(ServerPlayer pilot, JetDynamics airframe) {
            this.pilot = pilot;
            this.airframe = airframe;
        }
    }
}
