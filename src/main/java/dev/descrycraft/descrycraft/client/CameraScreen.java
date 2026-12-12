package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.descrycraft.descrycraft.camera.FieldCameraBlock;
import dev.descrycraft.descrycraft.camera.Photograph;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import dev.descrycraft.descrycraft.network.CameraAlbum;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.network.CameraClose;
import java.util.ArrayList;
import java.util.List;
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

    private CameraScreen(CameraAlbum album, Plate plate) {
        super(label(plate == null ? "field" : "copper"));
        this.album = album;
        this.plate = plate;
    }

    static void open(CameraAlbum data, IPayloadContext context) {
        var mc = Minecraft.getInstance();
        if (data.append()) {
            if (mc.gui.screen() instanceof CameraScreen screen && screen.plate == null
                    && screen.album.pos().equals(data.pos()) && screen.album.facing() == data.facing()) {
                // Empty incremental frame: the camera lost power.
                if (data.frames().isEmpty()) { screen.onClose(); return; }
                var frames = new ArrayList<>(screen.album.frames());
                frames.addAll(data.frames());
                int dropped = Math.max(0, frames.size() - Photograph.CAPACITY);
                screen.album = new CameraAlbum(data.pos(), data.facing(),
                        List.copyOf(frames.subList(dropped, frames.size())), false);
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
        var screen = new CameraScreen(new CameraAlbum(BlockPos.ZERO, Direction.NORTH, List.of(plate.exposure()), false), plate);
        mc.gui.setScreen(screen);
        screen.show(0);
    }

    public static CameraAlbum live() {
        return Minecraft.getInstance().gui.screen() instanceof CameraScreen s && s.index < 0 && s.plate == null
                ? s.album : null;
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
                || !FieldCameraBlock.behind(mc.player.getEyePosition(), album.pos(), album.facing())
                || !mc.player.isWithinBlockInteractionRange(album.pos(), 0.5)) onClose();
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
        if (index < 0) {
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
        g.text(font, title, 9, 6, copper ? GOLD : GREEN, false);
        Component info;
        if (copper) {
            info = label("remaining", (plate.remaining() + 1199) / 1200);
            g.centeredText(font, label("plate"), width / 2, height - 18, GOLD);
        } else {
            if (index < 0) info = label("thermal");
            else {
                long time = album.frames().get(index).time();
                long minutes = (time % 24000 * 60 / 1000 + 360) % 1440;
                info = Component.literal((index + 1) + " / " + n + "    D" + (time / 24000 + 1)
                        + "  " + String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60));
            }
            button(g, 8, 82, label("live"), index >= 0, mx, my);
            button(g, 95, 91, label("album", n), n > 0, mx, my);
            button(g, width - 106, 46, Component.literal("<"), index > 0, mx, my);
            button(g, width - 55, 46, Component.literal(">"), index >= 0 && index + 1 < n, mx, my);
        }
        g.text(font, info, width - 9 - font.width(info), 6, GOLD, false);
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
        if (y >= height - 24 && y < height - 6) {
            if (x >= 8 && x < 90) show(-1);
            else if (x >= 95 && x < 186 && n > 0) show(n - 1);
            else if (x >= width - 106 && x < width - 60 && index > 0) show(index - 1);
            else if (x >= width - 55 && x < width - 9 && index >= 0 && index + 1 < n) show(index + 1);
        } else if (index >= 0 && texture) {
            selected = (selected + 1) % album.frames().get(index).subjects().size();
        }
        return true;
    }
}
