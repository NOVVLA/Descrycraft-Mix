package dev.descrycraft.descrycraft.client;

import com.google.common.reflect.TypeToken;
import dev.descrycraft.descrycraft.item.PeriscopeItem;
import dev.descrycraft.descrycraft.network.DroneActionPayload;
import dev.descrycraft.descrycraft.network.GogglePayload;
import dev.descrycraft.descrycraft.network.ScopePayload;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

final class ScopeOverlay {
    private ScopeOverlay() {}

    static final int GOLD = 0xFFFFCF66;
    private static final int ORANGE = 0xFFFF753E;
    private static ScopePayload snapshot;
    private static ClientLevel world;

    static void register(RegisterRenderStateModifiersEvent event) {
        event.registerMapModifier((data, state) -> {
            if (world == null || !world.dimension().equals(data.dimension)) return;
            for (var contact : contacts()) {
                int x = Math.round(2F * (contact.pos().getX() - data.centerX) / (1 << data.scale));
                int z = Math.round(2F * (contact.pos().getZ() - data.centerZ) / (1 << data.scale));
                if (x < -128 || x > 127 || z < -128 || z > 127) continue;
                var icon = new MapRenderState.MapDecorationRenderState();
                icon.type = MapDecorationTypes.RED_MARKER;
                icon.atlasSprite = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.MAP_DECORATIONS)
                        .getSprite(icon.type.value().assetId());
                icon.x = (byte) x;
                icon.y = (byte) z;
                icon.renderOnFrame = true;
                state.decorations.add(icon);
            }
        });
        event.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {},
                (Entity entity, EntityRenderState state) -> {
                    if (entity instanceof LivingEntity) {
                        state.setRenderData(ChargeEffects.FADED, !state.isInvisible && ChargeEffects.focused(entity.getId()));
                    }
                    var camera = CameraScreen.live();
                    if (state instanceof net.minecraft.client.renderer.entity.state.LivingEntityRenderState living
                            && camera != null && camera.warm(entity.getBoundingBox().getCenter())) {
                        living.lightCoords = net.minecraft.util.LightCoordsUtil.FULL_BRIGHT;
                        living.setRenderData(CameraScreen.THERMAL, true);
                        living.hasRedOverlay = true;
                        living.outlineColor = 0;
                        return;
                    }
                    if (state instanceof AvatarRenderState avatar && entity instanceof Player player
                            && PeriscopeItem.raised(player)) avatar.xRot = 0;
                    if (entity.level() != world || snapshot == null || !(entity instanceof LivingEntity)) return;
                    for (var contact : snapshot.contacts()) {
                        if (contact.id() == entity.getId()) state.outlineColor = ORANGE;
                    }
                });
    }

    static void receive(ScopePayload data, IPayloadContext context) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().identifier().equals(data.dimension())) return;
        world = level;
        snapshot = data;
    }

    static void clear() {
        world = null;
        snapshot = null;
    }

    static void input() {
        var mc = Minecraft.getInstance();
        if (mc.level != world) clear();
        boolean raised = PeriscopeItem.raised(mc.player) && mc.gui.screen() == null && !DroneController.isLinked();
        // Consume the actual drop binding before vanilla, including Ctrl+Q and remapped keys.
        if (raised) {
            while (mc.options.keyDrop.consumeClick()) {
                if (mc.options.getCameraType().isFirstPerson()) send(DroneActionPayload.ACTION_SPOT);
            }
        }
        while (KeyMappings.MARK.consumeClick()) {
            if (raised && mc.options.getCameraType().isFirstPerson()) send(DroneActionPayload.ACTION_MARK);
        }
    }

    private static void send(int action) {
        ClientPacketDistributor.sendToServer(new DroneActionPayload(action, -1));
    }

    static void reticle(GuiGraphicsExtractor g) {
        var mc = Minecraft.getInstance();
        if (!PeriscopeItem.raised(mc.player) || !mc.options.getCameraType().isFirstPerson()
                || mc.gui.hud.isHidden() || mc.gui.screen() != null || DroneController.isLinked()) return;
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            int h = Math.abs(i) == 3 ? 3 : 1;
            g.fill(x + i * 6, y - h, x + i * 6 + 1, y + h + 1, 0xDDFFE8BB);
        }
        g.fill(x, y, x + 1, y + 1, GOLD);
        g.centeredText(mc.font, Component.translatable("scope.descrycraft.hint",
                mc.options.keyDrop.getTranslatedKeyMessage(), KeyMappings.MARK.getTranslatedKeyMessage()),
                x, y + g.guiHeight() / 4, GOLD);
    }

    static List<ScopePayload.Waypoint> points() {
        var mc = Minecraft.getInstance();
        return snapshot != null && world == mc.level && GogglePayload.worn(mc.player)
                ? snapshot.points() : List.of();
    }

    static List<ScopePayload.Contact> contacts() {
        return snapshot != null && Minecraft.getInstance().level == world ? snapshot.contacts() : List.of();
    }

    static boolean any() {
        return !points().isEmpty() || !contacts().isEmpty();
    }

    static void map(GuiGraphicsExtractor g, int x, int y, int w, int h, int cx, int cz, int scale) {
        for (var mark : points()) {
            BlockPos point = mark.pos();
            dot(g, x, y, w, h, point.getX() - cx, point.getZ() - cz, scale, GOLD);
        }
        for (var mob : contacts()) {
            dot(g, x, y, w, h, mob.pos().getX() - cx, mob.pos().getZ() - cz, scale, ORANGE);
        }
    }

    private static void dot(GuiGraphicsExtractor g, int x, int y, int w, int h, int dx, int dz, int scale, int color) {
        int sx = dx * scale + scale / 2, sy = dz * scale + scale / 2;
        double span = Math.max(Math.abs(sx) / (double) w, Math.abs(sy) / (double) h);
        int px = x + (int) Math.round(sx / Math.max(1, span)), py = y + (int) Math.round(sy / Math.max(1, span));
        g.fill(px - 3, py - 3, px + 4, py + 4, 0xDE101419);
        g.outline(px - 2, py - 2, 5, 5, color);
        if (span <= 1) g.fill(px - 1, py - 1, px + 2, py + 2, color);
    }
}
