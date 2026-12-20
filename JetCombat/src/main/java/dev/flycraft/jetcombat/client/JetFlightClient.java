package dev.flycraft.jetcombat.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.flycraft.jetcombat.network.FlightInput;
import dev.flycraft.jetcombat.network.FlightSnapshot;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.lwjgl.sdl.SDLScancode;

import java.util.HashMap;
import java.util.Map;

public final class JetFlightClient {
    private static final KeyMapping MODE = key("flight_mode", SDLScancode.SDL_SCANCODE_I);
    private static final Map<Integer, Sample> SAMPLES = new HashMap<>();

    private static ClientLevel level;
    private static int clientTick;
    private static int selected = -1;
    private static boolean requested;
    private static boolean vectoring;
    private static Vec3 aim = Vec3.ZERO;

    private JetFlightClient() {}

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.jetcombat." + name, KeyConflictContext.IN_GAME,
                InputConstants.Type.KEYBOARD, code, JetCombatClient.CATEGORY);
    }

    static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(MODE);
    }

    private static void resetLevel(ClientLevel current) {
        if (level == current) return;
        level = current;
        selected = -1;
        requested = false;
        vectoring = true;
        aim = Vec3.ZERO;
        SAMPLES.clear();
    }

    static void tick(Minecraft game, ReconDroneEntity drone) {
        resetLevel(game.level);
        clientTick++;
        SAMPLES.values().removeIf(sample -> clientTick - sample.received > 12);
        if (drone == null || drone.getId() != selected) {
            if (requested && selected >= 0 && game.getConnection() != null) send(false, 0, 0, Vec3.ZERO);
            selected = drone == null ? -1 : drone.getId();
            requested = false;
            vectoring = true;
        }

        boolean menu = game.gui.screen() != null;
        while (MODE.consumeClick()) {
            if (drone == null || menu) continue;
            requested = !requested;
            if (requested) aim = drone.getViewVector(1);
            else send(false, 0, 0, Vec3.ZERO);
        }
        if (requested && drone != null) {
            int lateral = menu ? 0 : axis(game.options.keyLeft, game.options.keyRight);
            var sprint = game.options.keySprint.getKey();
            boolean rudder = sprint.getType() == InputConstants.Type.KEYBOARD
                    ? sprint.getValue() > 0 && InputConstants.isKeyDown(sprint.getValue())
                    : game.options.keySprint.isDown();
            send(true, rudder ? 0 : lateral, rudder ? lateral : 0,
                    menu && velocity(drone) != null ? forward(drone) : aim);
        }
    }

    private static int axis(KeyMapping left, KeyMapping right) {
        return (right.isDown() ? 1 : 0) - (left.isDown() ? 1 : 0);
    }

    private static void send(boolean enabled, int roll, int rudder, Vec3 direction) {
        ClientPacketDistributor.sendToServer(new FlightInput(selected, enabled, direction, (byte) roll, (byte) rudder, vectoring));
    }

    static void receive(FlightSnapshot snapshot) {
        resetLevel(Minecraft.getInstance().level);
        if (!snapshot.enabled()) {
            SAMPLES.remove(snapshot.droneId());
            return;
        }
        Sample previous = SAMPLES.get(snapshot.droneId());
        if (previous != null && snapshot.tick() <= previous.current.tick()) return;
        Quaternionfc from = previous == null ? snapshot.attitude() : previous.current.attitude();
        SAMPLES.put(snapshot.droneId(), new Sample(from, snapshot, clientTick));
    }

    public static boolean captureMouse(ReconDroneEntity drone, float yawDelta, float pitchDelta) {
        if (!requested || drone.getId() != selected || !drone.jet()) return false;
        if (Minecraft.getInstance().gui.screen() != null || (yawDelta == 0 && pitchDelta == 0)) return true;
        if (!Float.isFinite(yawDelta) || !Float.isFinite(pitchDelta)) return true;
        Quaternionf pose = attitude(drone, 1);
        if (pose == null) {
            pose = new Quaternionf().rotationYXZ((float) Math.toRadians(180 - drone.getYRot()),
                    (float) Math.toRadians(-drone.getXRot()), 0);
        }
        Vector3f up = pose.transform(new Vector3f(0, 1, 0));
        Vector3f right = pose.transform(new Vector3f(1, 0, 0));
        var delta = new Quaternionf().rotateAxis((float) Math.toRadians(-yawDelta * 1.35), up)
                .rotateAxis((float) Math.toRadians(-pitchDelta * 1.35), right);
        Vector3f next = delta.transform(new Vector3f((float) aim.x, (float) aim.y, (float) aim.z)).normalize();
        aim = new Vec3(next.x, next.y, next.z);
        return true;
    }

    public static Quaternionf attitude(ReconDroneEntity drone, float partialTick) {
        Sample sample = sample(drone);
        return sample == null ? null : new Quaternionf(sample.previous)
                .slerp(sample.current.attitude(), Math.clamp(partialTick, 0, 1));
    }

    public static Quaternionf localAttitude(ReconDroneEntity drone, float partialTick) {
        return requested && drone.getId() == selected ? attitude(drone, partialTick) : null;
    }

    private static Sample sample(ReconDroneEntity drone) {
        if (drone.level() != level || !drone.jet() || drone.isDestroyed() || drone.isRecalling()
                || drone.isDetonated() || (drone.getId() == selected && !requested)) return null;
        return SAMPLES.get(drone.getId());
    }

    static Vec3 velocity(ReconDroneEntity drone) {
        Sample sample = sample(drone);
        return sample == null ? null : sample.current.velocity();
    }

    static Vec3 forward(ReconDroneEntity drone) {
        Quaternionf pose = attitude(drone, 1);
        if (pose == null) return drone.getViewVector(1);
        Vector3f forward = pose.transform(new Vector3f(0, 0, -1));
        return new Vec3(forward.x, forward.y, forward.z);
    }

    static boolean requested() { return requested; }
    static boolean vectoring() { return vectoring; }
    static boolean toggleVectoring() { return vectoring = !vectoring; }
    static Vec3 aim() { return aim; }

    private record Sample(Quaternionfc previous, FlightSnapshot current, int received) {}
}
