package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.network.GogglePayload;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.joml.Vector3fc;

/** Short lived, per-airframe scan history. No client block lookups through occluders. */
final class FlightGoggles {
    private static final int CYAN = 0xFF72E5D5;
    // Keep a bounded history even if the pilot repeatedly recovers and redeploys scouts.
    private static final LinkedHashMap<Integer, Feed> feeds = new LinkedHashMap<>(16, 0.75F, true);
    private static final Map<Integer, ArrayDeque<Vec3>> tracks = new HashMap<>();
    private static ClientLevel world;
    private static int clock;

    private record Echo(Vec3 point, int time) {}
    record Pixel(int x, int y) {}
    private static final class Feed {
        GogglePayload latest;
        int received;
        final LinkedHashMap<Long, GogglePayload.Sample> ground = new LinkedHashMap<>();
        final ArrayDeque<Echo> points = new ArrayDeque<>();
        SplatHistory cloud;

        void update(GogglePayload next) {
            received = clock;
            latest = next;
            if (next.gaussian() && next.enhanced()) {
                if (cloud == null) cloud = new SplatHistory();
                var level = Minecraft.getInstance().level;
                if (level != null && level.getEntity(next.id()) instanceof ReconDroneEntity drone)
                    cloud.update(ScanModels.refine(next.splats(), drone.getEyePosition()), clock);
            } else {
                cloud = null;
            }
            if (!next.enhanced() || cloud != null) points.clear();
            for (var sample : next.samples()) {
                if (sample.ground()) {
                    var p = sample.pos();
                    long key = ((long) p.getX() << 32) ^ (p.getZ() & 0xffffffffL);
                    ground.remove(key);
                    ground.put(key, sample);
                    if (ground.size() > 512) ground.pollFirstEntry();
                }
                if (next.enhanced() && cloud == null && sample.offset() >= 0) {
                    points.addLast(new Echo(sample.point(), clock));
                    if (points.size() > 1024) points.removeFirst();
                }
            }
        }
    }

    static void clear() {
        ScanModels.clear();
        feeds.clear();
        tracks.clear();
        world = null;
    }

    static void receive(GogglePayload packet, IPayloadContext context) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !GogglePayload.worn(mc.player)
                || !packet.dimension().equals(mc.level.dimension().identifier())) return;
        if (world != mc.level) {
            clear();
            world = mc.level;
        }
        feeds.computeIfAbsent(packet.id(), k -> new Feed()).update(packet);
        if (feeds.size() > 16) feeds.pollFirstEntry();
    }

    private static boolean visible(Feed feed) {
        return !DroneController.isLinked() || feed.latest.id() == DroneController.getLinkedId();
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != world || !GogglePayload.worn(mc.player) || !mc.player.isAlive()) {
            clear();
            return;
        }
        clock++;
        feeds.values().removeIf(f -> clock - f.received > 15 && (f.cloud == null
                || f.cloud.empty() || clock - f.received >= SplatHistory.MEMORY));
        var ids = new HashSet<Integer>();
        for (var feed : feeds.values()) {
            if (feed.cloud != null && clock % 5 == 0) feed.cloud.expire(clock);
            while (!feed.points.isEmpty() && clock - feed.points.getFirst().time() > 100) feed.points.removeFirst();
            if (visible(feed) && clock - feed.received <= 15) ids.addAll(feed.latest.marks());
        }
        tracks.keySet().retainAll(ids);
        for (int id : ids) {
            if (!(world.getEntity(id) instanceof LivingEntity entity) || !entity.isAlive() || entity == mc.player) {
                tracks.remove(id);
                continue;
            }
            Vec3 center = entity.getBoundingBox().getCenter();
            var trail = tracks.computeIfAbsent(id, k -> new ArrayDeque<>());
            if (!trail.isEmpty() && trail.getLast().distanceToSqr(center) > 16) trail.clear();
            trail.addLast(center);
            if (trail.size() > 31) trail.removeFirst();
        }
    }

    private static boolean enabled(Minecraft mc) {
        return GogglePayload.worn(mc.player) && mc.level != null && !mc.gui.hud.isHidden()
                && mc.gui.screen() == null && mc.player.isAlive();
    }

    static void tint(GuiGraphicsExtractor g) {
        if (enabled(Minecraft.getInstance())) g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x3D02101A);
    }

    static void render(GuiGraphicsExtractor g) {
        var mc = Minecraft.getInstance();
        if (!enabled(mc) || (feeds.isEmpty() && !ScopeOverlay.any())) return;
        if (mc.getCameraEntity() instanceof ReconDroneEntity drone && drone.isDetonated()) return;
        Camera camera = mc.gameRenderer.mainCamera();
        if (!camera.isInitialized()) return;
        var view = new Projection(camera, g.guiWidth(), g.guiHeight(),
                g.guiHeight() * 0.5 / Math.tan(Math.toRadians(camera.getFov()) * 0.5));
        for (var mark : ScopeOverlay.points()) {
            var point = mark.pos();
            Pixel marker = view.project(Vec3.atCenterOf(point));
            if (marker != null) {
                g.outline(marker.x - 5, marker.y - 5, 11, 11, ScopeOverlay.GOLD);
                g.centeredText(mc.font, mark.name() + " " + Math.round(camera.position().distanceTo(Vec3.atCenterOf(point))) + " m",
                        marker.x, marker.y + 8, ScopeOverlay.GOLD);
            }
        }
        Feed focus = null;
        var cloud = new SplatOverlay(view, clock);
        double best = Double.MAX_VALUE;
        for (var feed : feeds.values()) {
            if (!visible(feed)) continue;
            if (feed.cloud != null) {
                feed.cloud.visit(cloud::add);
                var emitter = mc.level.getEntity(feed.latest.id());
                if (emitter != null) feed.cloud.pulses(pulse -> cloud.pulse(emitter.getEyePosition(), pulse));
            }
            if (clock - feed.received > 15) continue;
            double distance = feed.latest.center().distSqr(mc.player.blockPosition());
            if (distance < best) {
                best = distance;
                focus = feed;
            }
            // Project the original hit, without a second depth test from the viewer.
            for (var echo : feed.points) {
                Pixel p = view.project(echo.point());
                if (p == null) continue;
                int age = clock - echo.time();
                int alpha = 203 - age * 3 / 2;
                int color = echo.point().y > camera.position().y ? 0xFFD185 : 0x5DF2EA;
                g.fill(p.x, p.y, p.x + 1, p.y + 1, alpha << 24 | color);
            }
        }
        for (var contact : ScopeOverlay.contacts()) {
            var entity = mc.level.getEntity(contact.id());
            if (entity == mc.player) continue;
            if (entity instanceof LivingEntity mob && mob.isAlive()) {
                cloud.contact(PatrolScope.center(mob), mob.getBbWidth(), mob.getBbHeight());
            } else if (entity == null) {
                cloud.contact(Vec3.atCenterOf(contact.pos()), .65F, 1.5F);
            }
        }
        cloud.submit(g);
        if (focus == null && !ScopeOverlay.any()) return;
        for (var trail : tracks.values()) drawTrack(g, view, trail);
        drawMap(g, mc, focus);
    }

    private static void drawMap(GuiGraphicsExtractor g, Minecraft mc, Feed feed) {
        int scale = g.guiWidth() >= 480 && g.guiHeight() >= 300 ? 3 : 2;
        int radius = Math.clamp((g.guiHeight() / 2 - 72) / 2, 20, 15 * scale);
        int x = 13 + radius, y = g.guiHeight() / 2 - radius - 10;
        var origin = feed == null ? mc.player.blockPosition() : feed.latest.center();
        g.fill(x - radius - 2, y - radius - 15, x + radius + 3, y + radius + 3, 0xDA06121B);
        g.outline(x - radius - 2, y - radius - 15, 2 * radius + 5, 2 * radius + 18, 0xB641888B);
        String mode = feed == null ? Component.translatable("scope.descrycraft.contacts").getString()
                : Component.translatable(feed.cloud != null ? "hud.descrycraft.gaussian"
                : feed.latest.enhanced() ? "hud.descrycraft.cloud" : "hud.descrycraft.map").getString()
                + " #" + feed.latest.id();
        g.text(mc.font, mc.font.plainSubstrByWidth(mode, 2 * radius - 9), x - radius + 1, y - radius - 12, CYAN, false);
        g.text(mc.font, "N", x + radius - 6, y - radius - 12, CYAN, false);
        if (feed != null) for (var tile : feed.ground.values()) {
            int dx = tile.pos().getX() - origin.getX(), dz = tile.pos().getZ() - origin.getZ();
            if (Math.abs(dx) >= radius / scale || Math.abs(dz) >= radius / scale) continue;
            int tx = x + dx * scale, ty = y + dz * scale;
            g.fill(tx, ty, tx + scale, ty + scale, 0xFF000000 | tile.rgb());
        }
        g.outline(x - 2, y - 2, 5, 5, 0xFFFFFFFF);
        ScopeOverlay.map(g, x, y, radius - 3, radius - 3, origin.getX(), origin.getZ(), scale);
    }

    record Projection(Camera camera, int width, int height, double focal) {
        static double dot(Vec3 p, Vector3fc v) {
            return p.x * v.x() + p.y * v.y() + p.z * v.z();
        }

        Pixel project(Vec3 point) {
            Vec3 relative = point.subtract(camera.position());
            double depth = dot(relative, camera.forwardVector());
            if (depth < 0.15) return null;
            double sx = dot(relative, camera.leftVector()) / depth;
            double sy = dot(relative, camera.upVector()) / depth;
            double lens = PatrolScope.markerFocal(focal, sx, sy);
            if (lens == 0) return null;
            int x = (int) Math.round(width * 0.5 - sx * lens);
            int y = (int) Math.round(height * 0.5 - sy * lens);
            return x < 0 || x >= width || y < 0 || y >= height ? null : new Pixel(x, y);
        }
    }

    private static void drawTrack(GuiGraphicsExtractor g, Projection view, ArrayDeque<Vec3> trail) {
        Pixel now = view.project(trail.getLast());
        if (now == null) return;
        int i = 0;
        Vec3 previous = trail.getFirst();
        for (var position : trail) {
            if (i == trail.size() - 5) previous = position;
            if (i++ % 2 != 0) continue;
            Pixel p = view.project(position);
            if (p != null) g.fill(p.x, p.y, p.x + 2, p.y + 2, (55 + i * 6) << 24 | 0x6BE9F0);
        }
        g.outline(now.x - 3, now.y - 3, 7, 7, CYAN);
        if (trail.size() < 5) return;
        Vec3 velocity = trail.getLast().subtract(previous);
        if (velocity.lengthSqr() < 0.0004) return;
        Pixel tip = view.project(trail.getLast().add(velocity.scale(2)));
        if (tip == null) return;
        double dx = tip.x - now.x, dy = tip.y - now.y, length = Math.hypot(dx, dy);
        if (length < 2) return;
        dx /= length;
        dy /= length;
        int end = (int) Math.clamp(length, 6, 28);
        for (int n = 0; n <= end; n++) {
            int x = now.x + (int) Math.round(dx * n), y = now.y + (int) Math.round(dy * n);
            g.fill(x, y, x + 1, y + 1, 0xFFFFC86C);
            if (n < end - 3) continue;
            for (int sign : new int[]{-1, 1}) {
                int ax = x + (int) Math.round(sign * dy * (end - n));
                int ay = y - (int) Math.round(sign * dx * (end - n));
                g.fill(ax, ay, ax + 1, ay + 1, 0xFFFFC86C);
            }
        }
    }
}
