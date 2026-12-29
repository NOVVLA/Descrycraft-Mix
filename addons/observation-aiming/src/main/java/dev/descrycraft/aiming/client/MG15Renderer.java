package dev.descrycraft.aiming.client;

import com.mojang.math.Axis;
import dev.descrycraft.aiming.ObservationAiming;
import dev.descrycraft.aiming.block.MG15Entity;
import dev.descrycraft.aiming.block.AmmoSupplyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MG15Renderer implements BlockEntityRenderer<MG15Entity, MG15Renderer.State> {
    static final class State extends BlockEntityRenderState {
        float bolt, cover;
        float rotation, pitch, beltTravel, sweep;
        boolean inside;
        int links;
        boolean crate;
        final ItemStackRenderState link = new ItemStackRenderState();
    }

    public MG15Renderer(BlockEntityRendererProvider.Context context) {}
    @Override public State createRenderState() { return new State(); }
    @Override public AABB getRenderBoundingBox(MG15Entity gun) {
        return new AABB(gun.getBlockPos()).expandTowards(gun.facing().getUnitVec3())
                .minmax(new AABB(gun.feedPosition())).inflate(1.15);
    }

    @Override public void extractRenderState(MG15Entity gun, State state, float partial,
            Vec3 cameraPosition, ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(gun, state, partial, cameraPosition, breakProgress);
        state.rotation = 180F - gun.facing().toYRot();
        state.sweep = state.pitch = 0;
        state.inside = ClientSetup.insideOptic(gun);
        if (gun.getLevel() != null && gun.operator() != -1
                && gun.getLevel().getEntity(gun.operator()) instanceof net.minecraft.world.entity.player.Player player) {
            state.sweep = gun.yaw(player.getViewYRot(partial)) - gun.facing().toYRot();
            state.rotation -= state.sweep;
            state.pitch = MG15Entity.pitch(player.getViewXRot(partial));
        }
        float cycle = gun.getLevel() == null || gun.lastShot() < 0 ? 0
                : (gun.getLevel().getGameTime() - gun.lastShot()) + partial;
        state.bolt = cycle >= 0 && cycle < 2 ? (float) Math.sin(cycle * Math.PI / 2) * .075F : 0;
        state.cover = cycle >= 0 && cycle < .5F ? (float) Math.sin(cycle * Math.PI * 2) * 3 : 0;
        state.links = 0;
        if (gun.getLevel() != null && gun.getLevel().hasChunkAt(gun.feedPosition())
                && gun.getLevel().getBlockEntity(gun.feedPosition()) instanceof AmmoSupplyEntity feed) {
            state.links = Math.min(10, feed.rounds());
            state.crate = feed.getBlockState().is(ObservationAiming.AMMO_BOX.get());
            state.beltTravel = gun.lastShot() >= 0 && cycle >= 0 && cycle < 2 ? 1 - cycle / 2 : 0;
            if (state.links > 0) resolve(state.link, "mg15_feed_link");
        }
    }

    @Override public void submit(State state, com.mojang.blaze3d.vertex.PoseStack pose,
            SubmitNodeCollector collector, CameraRenderState camera) {
        // Local -Z points down the barrel. Rotate the entire assembly about the root block.
        pose.pushPose();
        pose.translate(.5F, .65F, .5F);
        pose.rotateDegrees(Axis.YP, state.rotation);
        pose.rotateDegrees(Axis.XP, -state.pitch + state.bolt * 2);
        pose.translate(0, -.15F, -.5F);
        draw(pose, collector, state.lightCoords, "mg15_light_body");
        if (!state.inside) draw(pose, collector, state.lightCoords, "mg15_trench_scope");
        pose.pushPose();
        pose.translate(0, 0, state.bolt);
        draw(pose, collector, state.lightCoords, "mg15_light_bolt");
        draw(pose, collector, state.lightCoords, "mg15_light_handle");
        pose.popPose();
        // The last ten rounds visibly retract toward the feed port.
        // Express the fixed feed port in the moving receiver's local coordinates.
        var port = new org.joml.Vector3f(.935F, state.crate ? -.13F : -.49F, 0)
                .rotateY((float) Math.toRadians(state.sweep))
                .rotateX((float) Math.toRadians(state.pitch)).add(0, .15F, .5F);
        for (int i = 0; i < state.links; i++) {
            float t = (i + state.beltTravel) / 10F;
            float rise = port.y - .178F;
            pose.pushPose();
            pose.translate(.097F + (port.x - .097F)*t, .178F + rise*t - .38F*t*(1-t), .20F + (port.z - .20F)*t);
            pose.rotateDegrees(Axis.YP, (float) Math.toDegrees(Math.atan2(.20F - port.z, port.x - .097F)));
            pose.rotateDegrees(Axis.ZP, (float) Math.toDegrees(Math.atan2(rise - .38F + .76F*t,
                    Math.hypot(port.x - .097F, port.z - .20F))));
            state.link.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
        pose.translate(0, 4F / 16F, 1.7F / 16F);
        pose.rotateDegrees(Axis.XP, state.cover);
        pose.translate(0, -4F / 16F, -1.7F / 16F);
        draw(pose, collector, state.lightCoords, "mg15_light_cover");
        pose.popPose();
    }

    private static void draw(com.mojang.blaze3d.vertex.PoseStack pose, SubmitNodeCollector collector,
                             int light, String name) {
        var model = new ItemStackRenderState();
        resolve(model, name);
        model.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
    }

    private static void resolve(ItemStackRenderState model, String name) {
        var stack = new ItemStack(ObservationAiming.LIGHT_MG15.get());
        stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(ObservationAiming.ID, name));
        var mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForTopItem(model, stack, ItemDisplayContext.NONE, mc.level, mc.player, 0);
    }
}
