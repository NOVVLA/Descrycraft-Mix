package dev.descrycraft.aiming.client;

import com.mojang.math.Axis;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import dev.descrycraft.aiming.ObservationAiming;
import dev.descrycraft.aiming.item.AssaultDrumItem;
import dev.descrycraft.aiming.item.LightMG15Item;
import dev.descrycraft.aiming.network.LightShot;
import dev.descrycraft.aiming.network.ScopeState;
import dev.descrycraft.aiming.network.TrenchShot;
import dev.descrycraft.aiming.block.MG15Entity;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import dev.descrycraft.descrycraft.client.PatrolScope;
import net.minecraft.client.Minecraft;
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
    private static boolean mounted, braced;
    private static float previousAim, aim, kick, lateral;
    private static BlockPos trenchScope;
    private static boolean scoped, useDown;
    private static float zoom, oldZoom;
    private static long lastTrenchShot = -2;
    private ClientSetup() {}

    public static void register(IEventBus bus) {
        PatrolScope.registerEmplacement(ClientSetup::opticActive);
        PatrolScope.registerEye(ClientSetup::eye);
        NeoForge.EVENT_BUS.addListener(ClientSetup::movement);
        bus.addListener(ClientSetup::payloads);
        bus.addListener(ClientSetup::poses);
        NeoForge.EVENT_BUS.addListener(ClientSetup::crosshair);
        bus.addListener(ClientSetup::renderers);
        NeoForge.EVENT_BUS.addListener(ClientSetup::hand);
        NeoForge.EVENT_BUS.addListener(ClientSetup::tick);
        NeoForge.EVENT_BUS.addListener(ClientSetup::input);
        NeoForge.EVENT_BUS.addListener(ClientSetup::cameraAngles);
        NeoForge.EVENT_BUS.addListener(ClientSetup::hud);
    }

    private static void crosshair(RenderGuiLayerEvent.Pre event) {
        if (opticActive() && VanillaGuiLayers.CROSSHAIR.equals(event.getName()))
            event.setCanceled(true);
    }

    private static void poses(RegisterRenderStateModifiersEvent event) {
        event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
            @Override public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
                if (avatar.getPose() != net.minecraft.world.entity.Pose.SWIMMING) return;
                for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    var pos = avatar.blockPosition().relative(side);
                    if (!avatar.level().hasChunkAt(pos)
                            || !(avatar.level().getBlockEntity(pos) instanceof MG15Entity gun)
                            || gun.operator() != avatar.getId()) continue;
                    float yaw = gun.yaw(avatar.getYRot());
                    float pitch = MG15Entity.pitch(avatar.getXRot());
                    state.swimAmount = 1;
                    state.isVisuallySwimming = true;
                    state.bodyRot = yaw;
                    state.yRot = 0;
                    state.xRot = pitch;
                    // Place the prone head just behind the eyepiece, even at full traverse.
                    var head = gun.pivot().add(Vec3.directionFromRotation(pitch, yaw).scale(-.62))
                            .add(Vec3.directionFromRotation(pitch - 90, yaw).scale(.14));
                    var origin = head.subtract(Vec3.directionFromRotation(0, yaw).scale(.68));
                    state.x = origin.x;
                    state.y = origin.y - .39;
                    state.z = origin.z;
                    return;
                }
            }
        });
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(ScopeState.TYPE, ScopeState.STREAM_CODEC,
                        (packet, context) -> {
                            trenchScope = packet.active() ? packet.pos() : null;
                            scoped = false;
                            zoom = oldZoom = 0;
                            var mc = Minecraft.getInstance();
                            useDown = mc.options.keyUse.isDown();
                            var gun = mountedGun();
                            if (gun != null && mc.player != null) {
                                mc.player.setYRot(gun.facing().toYRot());
                                mc.player.setXRot(0);
                            }
                        });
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
            previousAim = aim = kick = 0;
            lightSlot = -1;
            lastShot = lastTrenchShot = -2;
            return;
        }
        long now = mc.level.getGameTime();
        if (trenchScope != null) {
            var gun = mountedGun();
            if (gun == null || !mc.player.isAlive() || mc.options.keyShift.isDown()) {
                ClientPacketDistributor.sendToServer(new TrenchShot(trenchScope, false, true));
                trenchScope = null;
                scoped = false;
                return;
            }
            mc.player.setYRot(gun.yaw(mc.player.getYRot()));
            mc.player.setXRot(MG15Entity.pitch(mc.player.getXRot()));
            boolean use = mc.options.keyUse.isDown();
            if (use && !useDown && mc.gui.screen() == null) scoped = !scoped;
            useDown = use;
            oldZoom = zoom;
            zoom = Math.clamp(zoom + (scoped ? .34F : -.34F), 0F, 1F);
        }
        var held = mc.player.getMainHandItem();
        int slot = held.is(ObservationAiming.LIGHT_MG15.get()) ? mc.player.getInventory().getSelectedSlot() : -1;
        boolean hasDrum = slot >= 0 && LightMG15Item.hasDrum(held);
        if (slot != lightSlot || now < drumChanged) {
            drumChanged = -10;
            aim = kick = 0;
        }
        else if (hasDrum != mounted) drumChanged = now;
        lightSlot = slot;
        mounted = hasDrum;
        previousAim = aim;
        aim = Math.clamp(aim + (slot >= 0 && usingLight() ? .25F : -.25F), 0F, 1F);
        braced = slot >= 0 && LightMG15Item.braced(mc.player);
        if (mc.gui.screen() != null
                || !mc.options.keyAttack.isDown() || mc.player.isSpectator() || !mc.player.isAlive()
                || (trenchScope != null && !mc.options.getCameraType().isFirstPerson())) return;
        if (now < lastShot) lastShot = -2;
        if (now < lastTrenchShot) lastTrenchShot = -2;
        if (slot >= 0 && trenchScope == null) {
            if (now - lastShot < 2 || LightMG15Item.rounds(held) == 0
                    || (mc.player.isUsingItem() && !usingLight())) return;
            ClientPacketDistributor.sendToServer(new LightShot());
            lastShot = now;
            kick = (braced ? .21F : 1F) * (usingLight() ? 1F : 1.25F);
            lateral = mc.player.getRandom().nextFloat() * 2 - 1;
            mc.player.setXRot(Math.clamp(mc.player.getXRot() - kick * (1.35F
                    + mc.player.getRandom().nextFloat() * .85F), -90F, 90F));
            mc.player.setYRot(mc.player.getYRot() + lateral * kick * 1.3F);
        } else if (trenchScope != null && now - lastTrenchShot >= 2 && mc.level.hasChunkAt(trenchScope)) {
            ClientPacketDistributor.sendToServer(new TrenchShot(trenchScope, scoped, false));
            lastTrenchShot = now;
        }
    }

    private static void input(InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        if ((trenchScope != null && event.getKeyMapping() == mc.options.keyUse)
                || event.getKeyMapping() == mc.options.keyAttack && (trenchScope != null
                || (mc.player != null && mc.player.getMainHandItem().getItem() instanceof LightMG15Item))) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    private static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;
        var g = event.getGuiGraphics();
        if (trenchScope != null) {
            var gun = mountedGun();
            if (gun != null) g.text(mc.font, Integer.toString(gun.rounds()), 8, g.guiHeight() - 18, 0xFFE8D1A2, false);
            if (opticActive()) g.centeredText(mc.font, Component.translatable("scope.descryaiming.trench"),
                    g.guiWidth() / 2, 8, 0xFFCEAA6A);
            return;
        }
        var held = mc.player.getMainHandItem();
        if (held.getItem() instanceof LightMG15Item) {
            g.text(mc.font, roundsText(held), 8, g.guiHeight() - 18, braced ? 0xFF93E3AC : 0xFFE8D1A2, false);
        }
    }

    private static MG15Entity mountedGun() {
        var level = Minecraft.getInstance().level;
        return trenchScope != null && level != null && level.hasChunkAt(trenchScope)
                && level.getBlockEntity(trenchScope) instanceof MG15Entity gun ? gun : null;
    }

    private static void movement(MovementInputUpdateEvent event) {
        if (trenchScope != null && event.getEntity() == Minecraft.getInstance().player)
            event.getInput().keyPresses = net.minecraft.world.entity.player.Input.EMPTY;
    }

    private static boolean opticActive() {
        var mc = Minecraft.getInstance();
        return scoped && zoom >= 1 && trenchScope != null && mc.options.getCameraType().isFirstPerson()
                && mc.gameRenderer.mainCamera().entity() == mc.player;
    }

    static boolean insideOptic(MG15Entity gun) {
        return opticActive() && gun.getBlockPos().equals(trenchScope);
    }

    private static Vec3 eye(float partial) {
        var gun = mountedGun();
        var player = Minecraft.getInstance().player;
        if (gun == null || player == null) return null;
        float yaw = gun.yaw(player.getViewYRot(partial));
        float pitch = MG15Entity.pitch(player.getViewXRot(partial));
        var forward = Vec3.directionFromRotation(pitch, yaw);
        var up = Vec3.directionFromRotation(pitch - 90, yaw);
        // The ocular starts 2.61 model units from the butt, at height 13.41/16.
        double amount = oldZoom + (zoom - oldZoom) * partial;
        amount = amount * amount * (3 - 2 * amount);
        return gun.pivot().add(forward.scale(-.71 + .36 * amount))
                .add(up.scale(.36 + (13.41 / 16 - .65 - .36) * amount));
    }

    private static void cameraAngles(ViewportEvent.ComputeCameraAngles event) {
        var gun = mountedGun();
        if (gun == null || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        double age = gun.lastShot() < 0 ? 10 : (gun.getLevel().getGameTime() - gun.lastShot()) + event.getPartialTick();
        double pulse = age < 0 || age > 3 ? 0 : Math.sin(age * 2.1) * Math.exp(-age * 1.15);
        event.setYaw(gun.yaw(event.getYaw()) + (float) (pulse * .11 * Math.sin(gun.lastShot() * 1.7)));
        event.setPitch(MG15Entity.pitch(event.getPitch()) - (float) (pulse * .23));
    }

    private static String roundsText(net.minecraft.world.item.ItemStack stack) {
        return LightMG15Item.rounds(stack) + " / 100";
    }

    private static void hand(RenderHandEvent event) {
        if (trenchScope != null) { event.setCanceled(true); return; }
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
            float raised = previousAim + (aim - previousAim) * event.getPartialTick();
            raised = raised * raised * (3 - 2 * raised);
            float hip = 1 - raised;
            float recoil = shot * kick;
            // Ring center (8, 13.53, 16.475), relative to the item's (8,8,8) pivot.
            float sightHeight = (13.53F - 8F) * .64F / 16F;
            pose.translate(.24F * side * hip + .012F * lateral * recoil,
                    -.29F * hip - sightHeight * raised + .04F * change + .028F * recoil,
                    -.72F + .12F * raised + .063F * recoil);
            pose.rotateDegrees(Axis.YP, side * 12 * hip + lateral * recoil * 2);
            pose.rotateDegrees(Axis.ZP, side * 21F * change * hip + lateral * recoil * 4);
            pose.rotateDegrees(Axis.XP, recoil * 5.5F);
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
