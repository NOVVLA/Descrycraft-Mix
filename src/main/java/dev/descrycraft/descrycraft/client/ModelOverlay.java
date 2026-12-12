package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.entity.ComputeSession;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.network.ModelView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.network.handling.IPayloadContext;

final class ModelOverlay {
    private static final int GOLD = 0xFFFFEA36;
    private static ModelView lock;

    static void clear() { lock = null; }

    static void receive(ModelView data, IPayloadContext context) {
        if (data.drone() == DroneController.getLinkedId()) lock = data.mobs().isEmpty() ? null : data;
    }

    static void render(GuiGraphicsExtractor g, Minecraft mc, ReconDroneEntity drone, long millis) {
        if (!ComputeSession.available(drone)) return;
        int w = g.guiWidth(), h = g.guiHeight();
        int dx = (int) (w * ComputeSession.HALF_WIDTH), dy = (int) (h * ComputeSession.HALF_HEIGHT);
        if (lock == null || lock.drone() != drone.getId()) {
            int tint = millis / 400 % 2 == 0 ? GOLD : 0x70FFEA36;
            g.outline(w/2-dx, h/2-dy, 2*dx, 2*dy, tint);
            g.text(mc.font, "RV", w/2+dx+3, h/2-dy, tint, true);
            return;
        }
        var camera = mc.gameRenderer.mainCamera();
        if (!camera.isInitialized()) return;
        var view = new FlightGoggles.Projection(camera, w, h, h * 0.5 / Math.tan(Math.toRadians(camera.getFov()) * 0.5));
        var tip = view.project(lock.point());
        int left = w, right = 0, top = h, bottom = 0;
        for (int id : lock.mobs()) {
            if (!(mc.level.getEntity(id) instanceof Mob mob) || !mob.isAlive()) continue;
            var box = mob.getBoundingBox();
            var p = view.project(box.getCenter());
            if (p == null) continue;
            int size = (int) Math.clamp(view.focal() * box.getYsize() / Math.max(0.1, camera.position().distanceTo(box.getCenter())) / 2, 4, h/3);
            int width = (int) Math.clamp(size * box.getXsize() / Math.max(0.01, box.getYsize()), 3, w/3);
            left = Math.min(left, p.x()-width-4);
            right = Math.max(right, p.x()+width+4);
            top = Math.min(top, p.y()-size-4);
            bottom = Math.max(bottom, p.y()+size+4);
            if (tip != null) line(g, tip, p);
            g.outline(p.x()-width, p.y()-size, 2*width+1, 2*size+1, GOLD);
            g.fill(p.x()-1, p.y()-1, p.x()+2, p.y()+2, GOLD);
        }
        if (left < right) {
            left = Math.max(1, left);
            right = Math.min(w-1, right);
            top = Math.max(1, top);
            bottom = Math.min(h-1, bottom);
            g.outline(left, top, right-left, bottom-top, GOLD);
        }
        g.text(mc.font, "LB " + lock.mobs().size(), Math.min(w-52, right+3), Math.min(h-12, top), GOLD, true);
        if (tip != null) {
            int x = tip.x(), y = tip.y();
            g.outline(x-5, y-5, 11, 11, GOLD);
            g.fill(x-2, y-2, x+3, y+3, 0xFFFFFF80);
            g.centeredText(mc.font, Math.round(drone.position().distanceTo(lock.point())) + " m", x, y-16, GOLD);
        }
    }

    private static void line(GuiGraphicsExtractor g, FlightGoggles.Pixel a, FlightGoggles.Pixel b) {
        int dx = b.x()-a.x(), dy = b.y()-a.y();
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(a.x(), a.y());
        pose.rotate((float) Math.atan2(dy, dx));
        g.fill(0, 0, (int) Math.round(Math.hypot(dx, dy)), 1, 0xADFFEA36);
        pose.popMatrix();
    }
}
