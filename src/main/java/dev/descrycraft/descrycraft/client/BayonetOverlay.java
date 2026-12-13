package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.network.BayonetState;
import dev.descrycraft.descrycraft.network.DroneActionPayload;
import dev.descrycraft.descrycraft.server.ChargePath;
import dev.descrycraft.descrycraft.config.DescrycraftConfig;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import static dev.descrycraft.descrycraft.client.PatrolOverlay.ease;
import static dev.descrycraft.descrycraft.network.BayonetState.*;

public final class BayonetOverlay {
    private static final int TAP = 5;
    private static int phase, heldTicks, sprintTicks, slot = -1;
    private static Vec3 point = Vec3.ZERO, previous, cameraFrom, cameraTo, lastEye;
    private static ClientLevel world;
    private static ChargePath.Forecast estimate;
    private static float hitYaw, hitPitch, fromYaw, fromPitch, raised;
    private static long poseNanos, hitStart;
    private static boolean waiting;
    private static long phaseNanos, turnNanos, fovNanos;
    private static double phaseAge;
    private static float fovGain = 1;

    private static float age() {
        long now = System.nanoTime();
        var level = Minecraft.getInstance().level;
        if (phaseNanos != 0 && level != null && !level.tickRateManager().isFrozen()) {
            phaseAge += Math.min(.5, (now - phaseNanos) / 1e9) * level.tickRateManager().tickrate();
        }
        phaseNanos = now;
        return (float) phaseAge;
    }

    static void clear() {
        world = null;
        slot = -1;
        phase = IDLE;
        heldTicks = sprintTicks = 0;
        waiting = false;
        previous = cameraFrom = cameraTo = lastEye = null;
        estimate = null;
        phaseNanos = turnNanos = fovNanos = 0;
        phaseAge = 0;
        fovGain = 1;
        raised = 0;
        poseNanos = hitStart = 0;
    }

    static void receive(BayonetState data, IPayloadContext ctx) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || data.slot() != p.getInventory().getSelectedSlot()) return;
        if (world != mc.level || slot != data.slot()) clear();
        world = mc.level;
        slot = data.slot();
        phase = data.phase();
        point = data.point();
        if (phase == RUN || phase == HIT) ChargeEffects.launched();
        phaseNanos = turnNanos = System.nanoTime();
        phaseAge = 0;
        if (phase == RUN || phase == LAST_WIND) {
            cameraFrom = cameraTo = p.position();
            lastEye = p.getEyePosition();
        } else if (phase == HIT) {
            hitStart = phaseNanos;
            fromYaw = p.getYRot();
            fromPitch = p.getXRot();
            Vec3 d = point.subtract(p.getEyePosition());
            hitYaw = fromYaw + Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) - fromYaw);
            hitPitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        }
        if (phase != WIND && phase != LAST_WIND) waiting = false;
    }

    static boolean busy() { return phase != IDLE; }
    static boolean fitting() { return phase == FIT || phase == REMOVE; }
    static float fittingTime(float tick) {
        float t = Mth.clamp(age() / FIT_TIME, 0, 1);
        return phase == REMOVE ? 1 - t : t;
    }
    private static float impactTime() {
        return (System.nanoTime() - hitStart) / 600_000_000F;
    }

    static float rush() {
        long now = System.nanoTime();
        double dt = poseNanos == 0 ? .016 : Math.clamp((now - poseNanos) / 1e9, 0, .1);
        poseNanos = now;
        float goal = switch (phase) {
            case WIND -> ease(age() / WIND_TIME);
            case LAST_WIND -> ease(age() / LAST_WIND_TIME);
            case RUN -> 1;
            case HIT -> ease((1 - impactTime()) / .55F);
            default -> 0;
        };
        raised += (goal - raised) * (float) (1 - Math.exp(-dt * 26));
        return raised;
    }
    static float thrust() {
        if (phase != HIT) return 0;
        float t = impactTime();
        return ease(t / .26F) * ease((.86F - t) / .49F);
    }

    private static void send(int action) {
        ClientPacketDistributor.sendToServer(new DroneActionPayload(action, slot));
    }

    static void input() {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        boolean click = false;
        while (KeyMappings.BAYONET.consumeClick()) click = true;
        boolean lock = false;
        while (KeyMappings.LOCK_TARGET.consumeClick()) lock = true;
        if (PatrolOverlay.held()) {
            if (KeyMappings.LOCK_TARGET.same(mc.options.keyDrop)) {
                while (mc.options.keyDrop.consumeClick()) {}
            }
            if (lock) {
                ClientPacketDistributor.sendToServer(new DroneActionPayload(DroneActionPayload.ACTION_LOCK_TARGET, -1));
            }
        }
        if (!PatrolOverlay.held() || world != mc.level || slot != p.getInventory().getSelectedSlot()) {
            if (waiting && p != null && mc.level == world) send(DroneActionPayload.ACTION_RELEASE);
            clear();
            if (!PatrolOverlay.held()) return;
            world = mc.level;
            slot = p.getInventory().getSelectedSlot();
        }
        // F remains usable without swapping the rifle into the offhand.
        if (KeyMappings.BAYONET.same(mc.options.keySwapOffhand)) {
            while (mc.options.keySwapOffhand.consumeClick()) {}
        }
        boolean fixed = PatrolItem.fixed(p.getMainHandItem());
        if (age() > ChargePath.TICKS + 20 && busy()) phase = IDLE;
        var motion = previous == null ? Vec3.ZERO : p.position().subtract(previous);
        previous = p.position();
        var keys = p.input.keyPresses;
        boolean fast = fixed && keys.forward() && !keys.backward() && !keys.shift() && !keys.jump()
                && ChargePath.fullSprint(p, motion);
        sprintTicks = fast ? Math.min(3, sprintTicks + 1) : 0;
        if ((phase == RUN || phase == LAST_WIND) && cameraTo != null) {
            cameraFrom = cameraTo;
            cameraTo = p.position();
        }
        boolean down = KeyMappings.BAYONET.isDown();
        int threshold = ChargeEffects.emergency() ? 2 : TAP;
        if (!busy() && (click || heldTicks > 0)) {
            if (down) {
                if (++heldTicks >= threshold && fixed && !waiting) {
                    waiting = true;
                    send(DroneActionPayload.ACTION_WIND);
                }
            } else if (!waiting && (heldTicks < threshold || !fixed)) {
                send(DroneActionPayload.ACTION_BAYONET);
            }
        }
        if (!down) {
            if (waiting) send(DroneActionPayload.ACTION_RELEASE);
            waiting = false;
            heldTicks = 0;
        }
        if (!fixed || fitting() || phase == HIT) {
            estimate = null;
        } else if (estimate == null || phase != IDLE || p.tickCount % 2 == 0) {
            int left = phase == RUN ? Math.clamp(ChargePath.TICKS - (int) age(), 0, ChargePath.TICKS)
                    : ChargePath.TICKS;
            estimate = ChargePath.forecast(p, ChargePath.forward(p), left, ChargePath.sight(p));
        }
    }

    public static boolean driven(LocalPlayer player) {
        return (phase == RUN || phase == HIT || phase == LAST_WIND) && player.level() == world && player.isAlive()
                && player.getInventory().getSelectedSlot() == slot && PatrolItem.fixed(player.getMainHandItem());
    }

    public static boolean holdMovement(LocalPlayer p) {
        return ChargeEffects.stopped() || driven(p);
    }

    public static boolean turnInput(LocalPlayer p, double x, double y) {
        if (ChargeEffects.stopped() || phase == HIT && driven(p)) return true;
        if ((phase != RUN && phase != LAST_WIND) || !driven(p)) return false;
        long now = System.nanoTime();
        double dt = turnNanos == 0 ? .016 : Math.clamp((now - turnNanos) / 1e9, 0, .05);
        turnNanos = now;
        float yaw = (float) Math.clamp(x * .15, -135 * dt, 135 * dt);
        float pitch = (float) Math.clamp(y * .15, -90 * dt, 90 * dt);
        p.setYRot(p.getYRot() + yaw);
        p.setXRot(Mth.clamp(p.getXRot() + pitch, -70, 70));
        p.yRotO += yaw;
        p.xRotO = Mth.clamp(p.xRotO + pitch, -70, 70);
        return true;
    }

    public static Vec3 smoothCamera(Vec3 eye, float partial) {
        if (phase == HIT) {
            if (lastEye == null || lastEye.distanceToSqr(eye) > 5) return eye;
            return lastEye.lerp(eye, ease(impactTime() / .2F));
        }
        if (cameraFrom == null || cameraTo == null || cameraFrom.distanceToSqr(cameraTo) > 5) return eye;
        lastEye = eye.add(cameraFrom.lerp(cameraTo, partial).subtract(Minecraft.getInstance().player.position()));
        return lastEye;
    }

    static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (phase == HIT && PatrolOverlay.firstPerson()) {
            float t = ease(impactTime() / .26F);
            float yaw = Mth.lerp(t, fromYaw, hitYaw);
            float pitch = Mth.lerp(t, fromPitch, hitPitch);
            var p = Minecraft.getInstance().player;
            p.setYRot(yaw);
            p.setYHeadRot(yaw);
            p.setXRot(pitch);
            event.setYaw(yaw);
            event.setPitch(pitch);
            event.setRoll(0);
        } else if (phase == RUN && PatrolOverlay.firstPerson()) {
            float motion = motion();
            double t = System.nanoTime() / 1e9;
            event.setPitch(event.getPitch() + (float) Math.sin(t * 32) * .24F * motion);
            event.setYaw(event.getYaw() + (float) Math.sin(t * 23 + 1) * .16F * motion);
            event.setRoll(event.getRoll() + (float) Math.sin(t * 18) * .32F * motion);
        }
    }

    private static float motion() {
        var config = DescrycraftConfig.CLIENT;
        return config.comfortMode.get() ? 0 : config.motionStrength.get().floatValue();
    }

    static void fov(ViewportEvent.ComputeFov event) {
        var mc = Minecraft.getInstance();
        if (!PatrolOverlay.firstPerson()) return;
        long now = System.nanoTime();
        double dt = fovNanos == 0 ? .016 : Math.clamp((now - fovNanos) / 1e9, 0, .1);
        fovNanos = now;
        float target = switch (phase) {
            case WIND, LAST_WIND -> 1 + .24F * ease(age() / (phase == WIND ? WIND_TIME : LAST_WIND_TIME));
            case RUN -> 1.28F;
            case HIT -> 1.03F;
            default -> 1;
        };
        target = 1 + (target - 1) * motion();
        fovGain += (target - fovGain) * (float) (1 - Math.exp(-dt * 11));
        event.setFOV(event.getFOV() * fovGain);
    }

    static void distort(LevelRenderState state) {
        if ((phase != WIND && phase != RUN && phase != LAST_WIND) || !PatrolOverlay.firstPerson()) return;
        float t = age();
        float intensity = (phase == WIND || phase == LAST_WIND ? ease(t / 3) : ease(1 - t / 9)) * motion();
        var view = state.playerRenderState;
        view.nauseaEffectIntensity = Math.max(view.nauseaEffectIntensity, .16F * intensity);
        view.spinningEffectAngle = (phase == WIND ? t : t + WIND_TIME) * 11;
    }

    static void turn(net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent event) {
        if (phase == HIT && PatrolOverlay.held()) {
            event.setCinematicCameraEnabled(false);
            event.setMouseSensitivity(-.2F / .6F);
        } else if ((phase == RUN || phase == WIND || phase == LAST_WIND) && PatrolOverlay.held()) {
            event.setCinematicCameraEnabled(false);
            double raw = event.getMouseSensitivity() * .6 + .2;
            event.setMouseSensitivity((raw * Math.cbrt(.18) - .2) / .6);
        }
    }

    private static String meters(double blocks) {
        return String.format(Locale.ROOT, "%.1f m", blocks);
    }

    static void hud(GuiGraphicsExtractor g, float tick) {
        if (!PatrolOverlay.firstPerson()) return;
        var mc = Minecraft.getInstance();
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        if (phase == RUN) DroneHud.drawChargeStreaks(g, g.guiWidth(), g.guiHeight(), System.nanoTime() / 1_000_000,
                ease(age() / 4) * .85 * motion());
        if (phase == WIND || phase == RUN || phase == LAST_WIND) {
            float t = age();
            float amount = Mth.clamp(phase == RUN ? 1 - t / ChargePath.TICKS
                    : t / (phase == LAST_WIND ? LAST_WIND_TIME : WIND_TIME), 0, 1);
            int radius = Math.clamp(cy / 9, 12, 22);
            int count = (int) Math.ceil(radius * 2 * Math.PI);
            for (int i = 0; i < count; i++) {
                double angle = i * Math.PI * 2 / count;
                int x = cx + (int) Math.round(radius * Math.sin(angle));
                int y = cy - (int) Math.round(radius * Math.cos(angle));
                g.fill(x, y, x+1, y+1, i < count * amount ? 0xFFFFDE76 : 0x80403831);
            }
        }
        if (estimate == null || fitting() || phase == HIT) return;
        int x = g.guiWidth() - 14, h = Math.clamp(cy - 35, 42, 106), bottom = cy + h/2;
        int top = bottom - h;
        int reachable = bottom - (int) Math.round(h * estimate.distance() / ChargePath.RANGE);
        boolean ready = sprintTicks == 3 || phase == WIND || phase == RUN || phase == LAST_WIND || ChargeEffects.emergency();
        int tint = ready ? 0xFF84E7CE : 0xFFC1C7C6;
        g.fill(x-2, top-2, x+5, bottom+2, 0xA0091216);
        g.fill(x, reachable, x+3, bottom, tint);
        for (int i = 0; i <= 3; i++) {
            int y = bottom - (int) Math.round(h * i * 10 / ChargePath.RANGE);
            g.fill(x+3, y, x+6, y+1, 0xFFE0E2D9);
        }
        String range = meters(estimate.distance());
        g.text(mc.font, range, x+3-mc.font.width(range), top-14, tint, true);
        String status = ready ? "ready" : "sprint";
        if (estimate.target() >= 0) {
            int y = bottom - (int) Math.round(h * Math.min(1, estimate.target() / ChargePath.RANGE));
            int color = estimate.reachable() ? 0xFFFFDD60 : 0xFFFF856A;
            g.fill(x-5, y-1, x+6, y+1, color);
            String label = meters(estimate.target());
            g.text(mc.font, label, x-8-mc.font.width(label), y-4, color, true);
            if (!estimate.reachable()) status = estimate.blocked() ? "blocked" : "far";
            else if (ready) status = "in_range";
        } else if (estimate.blocked()) status = "blocked";
        if (estimate.jump() && (estimate.target() < 0 || estimate.reachable())) status = "jump";
        var hint = Component.translatable("bayonet.descrycraft." + status);
        g.text(mc.font, hint, x+3-mc.font.width(hint), bottom+6, tint, true);
    }
}
