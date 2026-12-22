package dev.descrycraft.aiming.client;

import com.mojang.math.Axis;
import dev.descrycraft.aiming.ObservationAiming;
import dev.descrycraft.aiming.item.AssaultDrumItem;
import dev.descrycraft.aiming.item.LightMG15Item;
import dev.descrycraft.aiming.network.LightShot;
import dev.descrycraft.aiming.network.ScopeState;
import dev.descrycraft.aiming.network.TrenchShot;
import dev.descrycraft.aiming.block.MG15Block;
import dev.descrycraft.descrycraft.client.PatrolScope;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

public final class ClientSetup {
    private static long lastShot = -2, drumChanged = -10;
    private static int lightSlot = -1;
    private static boolean mounted;
    private static BlockPos trenchScope;
    private static long lastTrenchShot = -2;
    private ClientSetup() {}

    public static void register(IEventBus bus) {
        PatrolScope.registerEmplacement(() -> trenchScope != null && !usingLight());
        bus.addListener(ClientSetup::payloads);
        bus.addListener(ClientSetup::renderers);
        NeoForge.EVENT_BUS.addListener(ClientSetup::hand);
        NeoForge.EVENT_BUS.addListener(ClientSetup::tick);
        NeoForge.EVENT_BUS.addListener(ClientSetup::input);
        NeoForge.EVENT_BUS.addListener(ClientSetup::fov);
        NeoForge.EVENT_BUS.addListener(ClientSetup::cameraAngles);
        NeoForge.EVENT_BUS.addListener(ClientSetup::hud);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(ScopeState.TYPE, ScopeState.STREAM_CODEC,
                        (packet, context) -> trenchScope = packet.active() ? packet.pos() : null);
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ObservationAiming.MG15_ENTITY.get(), MG15Renderer::new);
    }

    private static boolean usingLight() {
        var mc = Minecraft.getInstance();
        return mc.player != null && LightMG15Item.class.isInstance(mc.player.getUseItem().getItem());
    }

    private static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            trenchScope = null;
            lightSlot = -1;
            lastShot = lastTrenchShot = -2;
            return;
        }
        long now = mc.level.getGameTime();
        var held = mc.player.getMainHandItem();
        int slot = held.is(ObservationAiming.LIGHT_MG15.get()) ? mc.player.getInventory().getSelectedSlot() : -1;
        boolean hasDrum = slot >= 0 && LightMG15Item.hasDrum(held);
        if (slot != lightSlot || now < drumChanged) drumChanged = -10;
        else if (hasDrum != mounted) drumChanged = now;
        lightSlot = slot;
        mounted = hasDrum;
        if (mc.gui.screen() != null
                || !mc.options.getCameraType().isFirstPerson() || !mc.mouseHandler.isLeftPressed()) return;
        if (now < lastShot) lastShot = -2;
        if (now < lastTrenchShot) lastTrenchShot = -2;
        if (usingLight()) {
            if (now - lastShot < 2 || LightMG15Item.rounds(mc.player.getUseItem()) == 0) return;
            ClientPacketDistributor.sendToServer(new LightShot());
            lastShot = now;
        } else if (trenchScope != null && now - lastTrenchShot >= 2 && mc.level.hasChunkAt(trenchScope)) {
            // Use the same optical axis (including shake) that produced the last displayed frame.
            var camera = mc.gameRenderer.mainCamera();
            var eye = camera.position();
            var forward = camera.forwardVector();
            var ray = new Vec3(forward.x(), forward.y(), forward.z());
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(ray.scale(128)),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE,
                    net.minecraft.world.phys.shapes.CollisionContext.empty()));
            Vec3 point = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
                    ? eye.add(ray.scale(128)) : hit.getLocation();
            ClientPacketDistributor.sendToServer(new TrenchShot(trenchScope, point));
            lastTrenchShot = now;
        }
    }

    private static void input(InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        if (event.getKeyMapping() == mc.options.keyAttack && (usingLight() || trenchScope != null)) event.setCanceled(true);
    }

    private static void fov(ViewportEvent.ComputeFov event) {
        // PatrolScope already magnifies the mounted optic.
        if (usingLight()) event.setFOV(event.getFOV() * .25F);
    }

    private static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if ((!usingLight() && trenchScope == null) || mc.gui.hud.isHidden()) return;
        var g = event.getGuiGraphics();
        if (trenchScope != null && !usingLight()) {
            int w = g.guiWidth(), h = g.guiHeight(), edge = Math.min(w, h) / 10;
            g.fill(0, 0, w, edge, 0x8010181B);
            g.fill(0, h - edge, w, h, 0x8010181B);
            g.fill(0, edge, edge, h - edge, 0x8010181B);
            g.fill(w - edge, edge, w, h - edge, 0x8010181B);
            g.centeredText(mc.font, Component.translatable("scope.descryaiming.trench"),
                    w / 2, 8, 0xFFCEAA6A);
            return;
        }
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        int outer = Math.min(g.guiWidth(), g.guiHeight()) / 3;
        // The anti-air ring is deliberately not a center-cross reticle.
        ring(g, x, y, outer, 0xE8C79A52);
        ring(g, x, y, outer * 3 / 4, 0xA8E5D5AE);
        for (int degree = 0; degree < 360; degree += 30) {
            if (degree % 90 == 0) continue;
            double a = Math.toRadians(degree);
            int px = x + (int) (Math.cos(a) * outer * 3 / 4);
            int py = y + (int) (Math.sin(a) * outer * 3 / 4);
            g.fill(px - 1, py - 1, px + 2, py + 2, 0xD0E5D5AE);
        }
        g.text(mc.font, roundsText(mc.player.getUseItem()), 8, g.guiHeight() - 18, 0xFFE8D1A2, false);
    }

    private static void cameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (trenchScope == null || usingLight()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.hasChunkAt(trenchScope)) { trenchScope = null; return; }
        var state = mc.level.getBlockState(trenchScope);
        if (!state.is(ObservationAiming.MG15.get()) || state.getValue(MG15Block.PART)) { trenchScope = null; return; }
        double t = mc.level.getGameTime() + event.getPartialTick();
        float yawJitter = (float) (Math.sin(t * 1.17) * .38 + Math.sin(t * .37) * .29);
        float pitchJitter = (float) (Math.sin(t * .83) * .28 + Math.cos(t * .29) * .24);
        event.setYaw(state.getValue(MG15Block.FACING).toYRot() + yawJitter);
        event.setPitch(Math.clamp(event.getPitch() + pitchJitter, -80, 80));
    }

    private static String roundsText(net.minecraft.world.item.ItemStack stack) {
        return LightMG15Item.rounds(stack) + " / 100";
    }

    private static void ring(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int i = 0; i < 180; i++) {
            double a = i * Math.PI / 90;
            int x = cx + (int) Math.round(Math.cos(a) * r);
            int y = cy + (int) Math.round(Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static void hand(RenderHandEvent event) {
        if (!(event.getItemStack().getItem() instanceof LightMG15Item)
                && !(event.getItemStack().getItem() instanceof AssaultDrumItem)) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        event.setCanceled(true);
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var pose = event.getPoseStack();
        pose.pushPose();
        pose.setIdentity();
        pose.mulPose(mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState
                .viewRotationMatrix.invert(new Matrix4f()));
        float side = mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
        if (event.getItemStack().getItem() instanceof AssaultDrumItem) {
            pose.translate(.28F * side, -.23F, -.61F);
            pose.scale(.43F, .43F, .43F);
            draw(event, "mg15_drum");
        } else {
            // ItemStackRenderState already divides model coordinates by 16.
            float age = (mc.level.getGameTime() - lastShot) + event.getPartialTick();
            float shot = age >= 0 && age < 2 ? (float) Math.sin(age * Math.PI / 2) : 0;
            float progress = Math.clamp(((mc.level.getGameTime() - drumChanged) + event.getPartialTick()) / 9F, 0F, 1F);
            float change = (float) Math.sin(progress * Math.PI);
            pose.translate(.24F * side, -.29F + .04F * change, -.72F + .027F * shot);
            pose.rotateDegrees(Axis.YP, side * 12);
            pose.rotateDegrees(Axis.ZP, side * 21F * change);
            pose.rotateDegrees(Axis.XP, shot * 1.7F);
            pose.scale(.64F, .64F, .64F);
            draw(event, "mg15_light_body");
            draw(event, "mg15_light_sight");
            float bolt = shot * .075F;
            pose.pushPose();
            pose.translate(0, 0, bolt);
            draw(event, "mg15_light_bolt");
            draw(event, "mg15_light_handle");
            pose.popPose();
            pose.pushPose();
            pose.translate(0, 4F / 16F, 1.7F / 16F);
            pose.rotateDegrees(Axis.XP, shot * 3 + change * 14);
            pose.translate(0, -4F / 16F, -1.7F / 16F);
            draw(event, "mg15_light_cover");
            pose.popPose();
            if (mounted || progress < 1) {
                float travel = mounted ? 1 - progress : progress;
                travel = travel * travel * (3 - 2 * travel);
                pose.pushPose();
                pose.translate(.19F * travel, -.58F * travel, .05F * travel);
                pose.rotateDegrees(Axis.ZP, -18F * travel);
                draw(event, "mg15_mounted_drum");
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private static void draw(RenderHandEvent event, String model) {
        var mc = Minecraft.getInstance();
        var stack = new net.minecraft.world.item.ItemStack(
                ObservationAiming.LIGHT_MG15.get().asItem());
        stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(ObservationAiming.ID, model));
        var render = new ItemStackRenderState();
        mc.getItemModelResolver().updateForTopItem(render, stack, ItemDisplayContext.NONE, mc.level, mc.player, 0);
        render.submit(event.getPoseStack(), event.getSubmitNodeCollector(), event.getPackedLight(),
                OverlayTexture.NO_OVERLAY, 0);
    }
}
