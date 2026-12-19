package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.descrycraft.descrycraft.camera.FieldCameraBlock;
import dev.descrycraft.descrycraft.camera.Photograph;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import dev.descrycraft.descrycraft.camera.Rangefinder;
import dev.descrycraft.descrycraft.firecontrol.FireControlRegistry;
import dev.descrycraft.descrycraft.network.CameraAlbum;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.network.CameraClose;
import dev.descrycraft.descrycraft.network.FireControlShot;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class CameraScreen extends Screen {
    public static final ContextKey<Boolean> THERMAL = new ContextKey<>(DescrycraftClient.id("thermal"));
    private static final Identifier PRINT = DescrycraftClient.id("developed_photo");
    private static final int WHITE = 0xFFF1F2EA, GOLD = 0xFFFFBF71, GREEN = 0xFF89E8CB, INK = 0xF50C151D;
    private CameraAlbum album;
    private final Plate plate;
    private int index = -1, selected;
    private boolean texture;
    private boolean thermal = true;
    private Rangefinder finder;
    private int lens, zoom = 1;
    private int weapon = -1;
    private boolean trigger;
    private Rangefinder targeting;
    private long lastFireTick = -2;
    private double cropX, cropY;

    private CameraScreen(CameraAlbum album, Plate plate) {
        super(label(plate == null ? "field" : "copper"));
        this.album = album;
        this.plate = plate;
    }

    @Override protected void init() {
        resetOptics();
    }

    private void resetOptics() {
        var window = Minecraft.getInstance().getWindow();
        targeting = new Rangefinder(album.lenses(), album.facing(),
                window.getWidth() / (double) Math.max(1, window.getHeight()));
        finder = album.lenses().size() > 1 ? targeting : null;
        trigger = false;
        weapon = -1;
        lens = 0;
        zoom = 1;
        cropX = cropY = 0;
    }

    static void open(CameraAlbum data, IPayloadContext context) {
        var mc = Minecraft.getInstance();
        if (data.append()) {
            if (mc.gui.screen() instanceof CameraScreen screen && screen.plate == null
                    && screen.album.pos().equals(data.pos()) && screen.album.facing() == data.facing()) {
                if (data.lenses().isEmpty()) { screen.onClose(); return; }
                var frames = new ArrayList<>(screen.album.frames());
                frames.addAll(data.frames());
                int dropped = Math.max(0, frames.size() - Photograph.CAPACITY);
                boolean changed = !screen.album.lenses().equals(data.lenses());
                if (screen.weapon >= 0 && (screen.weapon >= screen.album.weapons().size()
                        || screen.weapon >= data.weapons().size()
                        || !screen.album.weapons().get(screen.weapon).sameGun(data.weapons().get(screen.weapon)))) {
                    screen.weapon = -1;
                    screen.trigger = false;
                }
                screen.album = new CameraAlbum(data.pos(), data.facing(),
                        List.copyOf(frames.subList(dropped, frames.size())), false, data.lenses(), data.control(), data.weapons());
                if (changed) screen.resetOptics();
                if (dropped > 0 && screen.index >= 0) {
                    if (screen.index < dropped) screen.show(0);
                    else screen.index -= dropped;
                }
            }
            return;
        }
        if (mc.player != null && !DroneController.isLinked()) mc.gui.setScreen(new CameraScreen(data, null));
    }

    public static void inspect(Plate plate) {
        var mc = Minecraft.getInstance();
        var screen = new CameraScreen(new CameraAlbum(BlockPos.ZERO, Direction.NORTH, List.of(plate.exposure()), false,
                List.of(BlockPos.ZERO), false, List.of()), plate);
        mc.gui.setScreen(screen);
        screen.show(0);
    }

    public static CameraScreen live() {
        return Minecraft.getInstance().gui.screen() instanceof CameraScreen s && s.index < 0 && s.plate == null
                ? s : null;
    }

    public static boolean thermal() {
        var screen = live();
        return screen != null && screen.thermal;
    }

    public Direction facing() { return album.facing(); }

    public Vec3 nextEye() {
        if (finder == null) return Vec3.atCenterOf(album.pos()).add(facing().getUnitVec3().scale(.53));
        lens = (lens + 1) % album.lenses().size();
        return finder.strip(lens).eye();
    }

    boolean warm(Vec3 pos) {
        return thermal && (finder == null || finder.warm(Minecraft.getInstance().level, pos));
    }

    record Sweep(Rangefinder optics, Rangefinder.Strip strip, boolean thermal, int zoom, double x, double y) {}

    Sweep sweep() {
        return finder == null ? null : new Sweep(finder, finder.strip(lens), thermal, zoom, cropX, cropY);
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("camera.descrycraft." + key, args);
    }

    @Override public void tick() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || DroneController.isLinked()) {
            onClose();
            return;
        }
        if (plate != null) return;
        var state = mc.level.getBlockState(album.pos());
        if (!state.is(ModBlocks.FIELD_CAMERA.get()) || state.getValue(FieldCameraBlock.FACING) != album.facing()
                || (album.lenses().size() == 1 && !FieldCameraBlock.behind(mc.player.getEyePosition(), album.pos(), album.facing()))
                || !mc.player.isWithinBlockInteractionRange(album.pos(), 0.5)) { onClose(); return; }
        if (index < 0 && trigger && weapon >= 0 && mc.level.getGameTime() - lastFireTick >= 2 && mc.isWindowActive()) {
            double mx = mc.mouseHandler.xpos() * width / mc.getWindow().getScreenWidth();
            double my = mc.mouseHandler.ypos() * height / mc.getWindow().getScreenHeight();
            if (my >= 19 && my < height - 29) fireAt(mx, my);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {}

    private void release() {
        if (texture) Minecraft.getInstance().getTextureManager().release(PRINT);
        texture = false;
    }

    @Override public void removed() {
        release();
        if (plate == null && Minecraft.getInstance().getConnection() != null)
            ClientPacketDistributor.sendToServer(new CameraClose(album.pos()));
        super.removed();
    }

    private void show(int next) {
        release();
        trigger = false;
        index = next;
        selected = 0;
        if (index < 0) return;
        var shot = album.frames().get(index);
        if (shot.subjects().isEmpty()) return;
        Minecraft.getInstance().getTextureManager().register(PRINT, PhotoPrint.develop(shot, plate != null));
        texture = true;
    }

    private void button(GuiGraphicsExtractor g, int x, int w, Component text, boolean active, int mx, int my) {
        int y = height - 24;
        boolean hover = active && mx >= x && mx < x + w && my >= y && my < y + 18;
        g.fill(x, y, x + w, y + 18, hover ? 0xFF38555A : 0xFF1C303A);
        g.centeredText(font, text, x + w / 2, y + 5, active ? GREEN : 0xFF79838A);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        boolean copper = plate != null;
        int n = album.frames().size();
        boolean array = index < 0 && finder != null;
        if (array) {
            rangeOverlay(g, mx, my);
        } else if (index < 0 && weapon >= 0) {
            g.outline(mx - 4, my - 4, 9, 9, GREEN);
            g.fill(mx, my, mx + 1, my + 1, GOLD);
        } else if (index < 0) {
            int cx = width / 2, cy = height / 2;
            int dx = (int) (height * Photograph.HALF_X * 0.55), dy = (int) (height * Photograph.HALF_Y * 0.55);
            for (int i : new int[]{-1, 1}) for (int j : new int[]{-1, 1}) {
                int x = cx + i * dx, y = cy + j * dy;
                g.fill(x - (i > 0 ? 10 : 0), y, x + (i < 0 ? 10 : 0) + 1, y + 1, WHITE);
                g.fill(x, y - (j > 0 ? 10 : 0), x + 1, y + (j < 0 ? 10 : 0) + 1, WHITE);
            }
            g.fill(cx - 3, cy, cx + 4, cy + 1, GOLD);
            g.fill(cx, cy - 3, cx + 1, cy + 4, GOLD);
        } else {
            g.fill(0, 0, width, height, copper ? 0xFF251B14 : 0xFF070E13);
            int w = Math.min(width - 20, (height - (copper ? 60 : 83)) * 8 / 5);
            int h = w * 5 / 8, x = (width - w) / 2, y = 25 + (height - (copper ? 60 : 83) - h) / 2;
            g.outline(x - 2, y - 2, w + 4, h + 4, copper ? 0xFFCE895E : 0xFF537A82);
            if (!texture) g.centeredText(font, label("empty"), width / 2, height / 2, GOLD);
            else {
                g.blit(PRINT, x, y, x + w, y + h, 0, 1, 0, 1);
                if (!copper) annotate(g, album.frames().get(index), x, y, w, h);
            }
        }
        g.fill(0, 0, width, 19, INK);
        g.fill(0, height - 29, width, height, INK);
        g.text(font, array ? label("array", album.lenses().size()) :
                index < 0 && album.control() ? label("single") : title, 9, 6, copper ? GOLD : GREEN, false);
        if (index < 0 && album.control()) {
            int left = width / 2 - 98;
            boolean hover = mx >= left && mx < left + 196 && my >= 20 && my < 36;
            g.fill(left, 20, left + 196, 36, hover ? 0xFF38555A : INK);
            Component selector = label(album.weapons().isEmpty() ? "none_ready" : "fire_off");
            if (weapon >= 0) {
                var gun = album.weapons().get(weapon);
                var id = gun.provider();
                selector = label("select_weapon", weapon + 1, album.weapons().size(),
                        Component.translatable("firecontrol." + id.getNamespace() + "." + id.getPath()),
                        gun.rounds(), gun.capacity());
                g.centeredText(font, gun.pos().toShortString(), width / 2, 39, WHITE);
            }
            g.centeredText(font, selector, width / 2, 24, weapon < 0 ? GREEN : GOLD);
        }
        Component info;
        if (copper) {
            info = label("remaining", (plate.remaining() + 1199) / 1200);
            g.centeredText(font, label("plate"), width / 2, height - 18, GOLD);
        } else {
            if (index < 0) {
                info = label(thermal ? "thermal" : "standard");
                g.fill(width - 124, 2, width - 4, 17,
                        mx >= width - 124 && my < 19 ? 0xFF38555A : 0xFF1C303A);
            }
            else {
                long time = album.frames().get(index).time();
                long minutes = (time % 24000 * 60 / 1000 + 360) % 1440;
                info = Component.literal((index + 1) + " / " + n + "    D" + (time / 24000 + 1)
                        + "  " + String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60));
            }
            button(g, 8, 82, label(finder != null ? "range" : "live"), index >= 0, mx, my);
            button(g, 95, 91, label("album", n), n > 0, mx, my);
            if (array) {
                button(g, width - 106, 46, Component.literal("-"), zoom > 1, mx, my);
                g.centeredText(font, zoom + "x", width - 34, height - 19, GOLD);
            } else {
                button(g, width - 106, 46, Component.literal("<"), index > 0, mx, my);
                button(g, width - 55, 46, Component.literal(">"), index >= 0 && index + 1 < n, mx, my);
            }
        }
        g.text(font, info, width - 9 - font.width(info), 6, GOLD, false);
    }

    private void fireAt(double x, double y) {
        if (weapon < 0 || weapon >= album.weapons().size() || index >= 0 || y < 36 || y >= height - 29) return;
        var mc = Minecraft.getInstance();
        var aim = targeting.pick(mc.level, mc.player, cropX + x / width / zoom, cropY + (1 - y / height) / zoom);
        if (aim == null) return;
        var gun = album.weapons().get(weapon);
        if (gun.rounds() == 0) return;
        ClientPacketDistributor.sendToServer(new FireControlShot(album.pos(), gun, album.lenses().get(aim.lens()), aim.hit()));
        lastFireTick = mc.level.getGameTime();
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) trigger = false;
        return super.mouseReleased(event);
    }

    private Rangefinder.Reading reading(double x, double y) {
        var mc = Minecraft.getInstance();
        return finder.measure(mc.level, mc.player, cropX + x / width / zoom, cropY + (1 - y / height) / zoom);
    }

    private void rangeOverlay(GuiGraphicsExtractor g, int mx, int my) {
        if (my < 36 || my >= height - 29) return;
        var r = reading(mx, my);
        boolean stereo = r != null && r.baseline() > 0;
        int color = stereo ? GREEN : GOLD;
        g.outline(mx - 4, my - 4, 9, 9, 0xC0000000);
        g.outline(mx - 3, my - 3, 7, 7, color);
        g.fill(mx, my, mx + 1, my + 1, WHITE);
        String distance = r == null ? "-- m" : String.format(Locale.ROOT, "%.1f \u00b1 %.1f m", r.meters(), r.uncertainty());
        Component detail = stereo ? label("lock", r.views(), (int) r.baseline(), r.maxZoom())
                : label(r == null ? "miss" : "mono");
        int w = Math.max(font.width(distance), font.width(detail)) + 12;
        int x = mx + w + 12 < width ? mx + 9 : mx - w - 9;
        int y = Math.clamp(my - 30, 50, height - 57);
        g.fill(x, y, x + w, y + 26, INK);
        g.fill(x, y, x + 2, y + 26, color);
        g.text(font, distance, x + 6, y + 4, WHITE, false);
        g.text(font, detail, x + 6, y + 15, color, false);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (finder == null || index >= 0 || vertical == 0 || y < 19 || y >= height - 29) return false;
        int next = Math.max(1, zoom - 1);
        if (vertical > 0) {
            var r = reading(x, y);
            if (r == null || r.maxZoom() <= zoom) return true;
            next = zoom + 1;
        }
        // Keep the sampled point under the cursor as the crop changes.
        double shift = 1.0 / zoom - 1.0 / next;
        cropX = Math.clamp(cropX + x / width * shift, 0, 1 - 1.0 / next);
        cropY = Math.clamp(cropY + (1 - y / height) * shift, 0, 1 - 1.0 / next);
        zoom = next;
        return true;
    }

    private void annotate(GuiGraphicsExtractor g, Photograph frame, int x, int y, int w, int h) {
        var subjects = frame.subjects();
        for (int i = 0; i < subjects.size(); i++) {
            var p = subjects.get(i).center();
            int px = Math.clamp(x + w / 2 + (int) (h * p.x / p.z), x + 6, x + w - 6);
            int py = Math.clamp(y + h / 2 - (int) (h * p.y / p.z), y + 6, y + h - 6);
            int col = i == selected ? GOLD : GREEN;
            g.outline(px - 5, py - 5, 11, 11, col);
            g.centeredText(font, Integer.toString(i + 1), px, py - 15, col);
        }
        var subject = subjects.get(selected);
        var type = BuiltInRegistries.ENTITY_TYPE.getValue(subject.type());
        String name = type == null ? subject.name() : type.getDescription().getString();
        var target = subject.target().isEmpty() ? label("none").getString() : subject.target();
        var line = label("subject", selected + 1, subjects.size(), name, Math.round(subject.health() * 10) / 10F, target);
        g.centeredText(font, font.plainSubstrByWidth(line.getString(), width - 16), width / 2, height - 51, WHITE);
        if (subjects.size() > 1) g.centeredText(font, label("cycle"), width / 2, height - 40, GREEN);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (plate != null || e.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        double x = e.x(), y = e.y();
        int n = album.frames().size();
        trigger = false;
        if (index < 0 && y >= 20 && y < 36 && x >= width / 2 - 98 && x < width / 2 + 98
                && !album.weapons().isEmpty()) {
            weapon = (weapon + 2) % (album.weapons().size() + 1) - 1;
        } else if (index < 0 && y < 19 && x >= width - 124) {
            thermal = !thermal;
        } else if (y >= height - 24 && y < height - 6) {
            if (x >= 8 && x < 90) show(-1);
            else if (x >= 95 && x < 186 && n > 0) show(n - 1);
            else if (x >= width - 106 && x < width - 60 && index < 0 && zoom > 1) resetOptics();
            else if (x >= width - 106 && x < width - 60 && index > 0) show(index - 1);
            else if (x >= width - 55 && x < width - 9 && index >= 0 && index + 1 < n) show(index + 1);
        } else if (index >= 0 && texture) {
            selected = (selected + 1) % album.frames().get(index).subjects().size();
        } else if (weapon >= 0 && index < 0 && y >= 36 && y < height - 29) {
            trigger = !album.weapons().get(weapon).provider().equals(FireControlRegistry.LIVENS);
            fireAt(x, y);
        }
        return true;
    }
}
