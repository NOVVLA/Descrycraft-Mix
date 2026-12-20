package dev.flycraft.jetcombat.client;

import dev.flycraft.jetcombat.mixin.JetLookAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.joml.Vector3fc;

final class FlightHud {
    private static final int OUTLINE = 0xB0141920;
    private static final int NOSE = 0xFF73EEFF;
    private static final int COMMAND = 0xFFFFCF72;
    private static final int PATH = 0xFFA7F28B;
    private static final int WARNING = 0xFFFF695B;
    private static final int HIT = 0xFFFFFFFF;

    private FlightHud() {}

    static void render(RenderGuiEvent.Post event) {
        Minecraft game = Minecraft.getInstance();
        var drone = JetCombatClient.jet(game);
        if (drone == null || game.gui.hud.isHidden() || game.gui.screen() != null) return;
        Camera camera = game.gameRenderer.mainCamera();
        if (!camera.isInitialized()) return;

        GuiGraphicsExtractor gui = event.getGuiGraphics();
        Vec3 velocity = JetFlightClient.velocity(drone);
        Vec3 command = JetFlightClient.requested() ? JetFlightClient.aim()
                : Vec3.directionFromRotation(JetLookAccessor.jetcombat$getDesiredPitch(),
                    JetLookAccessor.jetcombat$getDesiredYaw());
        Point aim = project(gui, camera, command);
        Point nose = velocity == null ? project(gui, camera, drone.getViewVector(1.0F))
                : new Point(gui.guiWidth() / 2, gui.guiHeight() / 2);
        reticle(gui, nose, true, NOSE);
        reticle(gui, aim, false, COMMAND);
        if (JetCombatClient.showHit(drone.getId())) {
            reticle(gui, nose, true, HIT);
        }
        if (velocity != null && velocity.lengthSqr() > 1) {
            Point path = project(gui, camera, velocity.normalize());
            line(gui, path.x - 9, path.y + 3, 4, 1, PATH);
            line(gui, path.x + 6, path.y + 3, 4, 1, PATH);
            line(gui, path.x - 1, path.y + 6, 3, 1, PATH);
        }

        var status = JetCombatClient.status(drone.getId());
        var label = Component.translatable(status == null ? "hud.jetcombat.waiting"
                : status.overheated() ? "hud.jetcombat.overheated" : "hud.jetcombat.heat");
        int colour = status != null && status.overheated() ? WARNING : NOSE;
        int textWidth = game.font.width(label);
        int cx = gui.guiWidth() / 2;
        int y = gui.guiHeight() / 2 + 24;
        final int halfWidth = 28;
        gui.fill(cx - halfWidth, y, cx + halfWidth, y + 4, OUTLINE);
        if (status != null) {
            int fill = Math.clamp(status.heat(), 0, 100) * (2 * halfWidth - 2) / 100;
            if (fill > 0) gui.fill(cx - halfWidth + 1, y + 1, cx - halfWidth + 1 + fill, y + 3, colour);
        }
        gui.text(game.font, label, cx - textWidth / 2, y + 7, colour, true);
        Component mode = velocity != null
                ? Component.translatable(JetFlightClient.vectoring() ? "hud.jetcombat.p1_tvc" : "hud.jetcombat.p1",
                    Math.round(velocity.length()))
                : Component.translatable(JetFlightClient.requested() ? "hud.jetcombat.p1_waiting" : "hud.jetcombat.p0");
        gui.text(game.font, mode, cx - game.font.width(mode) / 2, y + 19, velocity != null ? PATH : COMMAND, true);
    }

    private static Point project(GuiGraphicsExtractor gui, Camera camera, Vec3 direction) {
        int cx = gui.guiWidth() / 2;
        int cy = gui.guiHeight() / 2;
        double focal = cy / Math.tan(Math.toRadians(Math.clamp(camera.getFov(), 1, 170)) / 2.0);
        double depth = Math.max(0.05, dot(direction, camera.forwardVector()));
        double x = -focal * dot(direction, camera.leftVector()) / depth;
        double y = -focal * dot(direction, camera.upVector()) / depth;
        double limit = Math.max(1.0, Math.max(Math.abs(x) / Math.max(1, cx - 16),
                Math.abs(y) / Math.max(1, cy - 16)));
        return new Point(cx + (int) Math.round(x / limit), cy + (int) Math.round(y / limit));
    }

    private static double dot(Vec3 a, Vector3fc b) {
        return a.x * b.x() + a.y * b.y() + a.z * b.z();
    }

    private static void reticle(GuiGraphicsExtractor gui, Point p, boolean nose, int colour) {
        int x = p.x();
        int y = p.y();
        if (nose) {
            line(gui, x - 10, y, 6, 1, colour);
            line(gui, x + 5, y, 6, 1, colour);
            line(gui, x, y - 10, 1, 6, colour);
            line(gui, x, y + 5, 1, 6, colour);
        } else {
            line(gui, x - 2, y - 3, 5, 1, colour);
            line(gui, x - 2, y + 3, 5, 1, colour);
            line(gui, x - 3, y - 2, 1, 5, colour);
            line(gui, x + 3, y - 2, 1, 5, colour);
        }
    }

    private static void line(GuiGraphicsExtractor gui, int x, int y, int w, int h, int colour) {
        gui.fill(x - 1, y - 1, x + w + 1, y + h + 1, OUTLINE);
        gui.fill(x, y, x + w, y + h, colour);
    }

    private record Point(int x, int y) {}
}
