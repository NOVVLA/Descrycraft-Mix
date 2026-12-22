package dev.descrycraft.aiming.client;

import com.mojang.math.Axis;
import dev.descrycraft.aiming.ObservationAiming;
import dev.descrycraft.aiming.block.MG15Entity;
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
        float rotation;
    }

    public MG15Renderer(BlockEntityRendererProvider.Context context) {}
    @Override public State createRenderState() { return new State(); }
    @Override public AABB getRenderBoundingBox(MG15Entity gun) {
        return new AABB(gun.getBlockPos()).expandTowards(gun.facing().getUnitVec3());
    }

    @Override public void extractRenderState(MG15Entity gun, State state, float partial,
            Vec3 cameraPosition, ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(gun, state, partial, cameraPosition, breakProgress);
        state.rotation = 180F - gun.facing().toYRot();
        float cycle = gun.getLevel() == null || gun.lastShot() < 0 ? 0
                : (gun.getLevel().getGameTime() - gun.lastShot()) + partial;
        state.bolt = cycle >= 0 && cycle < 2 ? (float) Math.sin(cycle * Math.PI / 2) * .075F : 0;
        state.cover = cycle >= 0 && cycle < .5F ? (float) Math.sin(cycle * Math.PI * 2) * 9 : 0;
    }

    @Override public void submit(State state, com.mojang.blaze3d.vertex.PoseStack pose,
            SubmitNodeCollector collector, CameraRenderState camera) {
        // Local -Z points down the barrel. Rotate the entire assembly about the root block.
        pose.pushPose();
        pose.translate(.5F, .5F, .5F);
        pose.rotateDegrees(Axis.YP, state.rotation);
        pose.translate(0, 0, -.5F);
        pose.scale(1F, 1F, 2F);
        draw(pose, collector, state.lightCoords, "mg15_light_body");
        draw(pose, collector, state.lightCoords, "mg15_trench_scope");
        pose.pushPose();
        pose.translate(0, 0, state.bolt);
        draw(pose, collector, state.lightCoords, "mg15_light_bolt");
        draw(pose, collector, state.lightCoords, "mg15_light_handle");
        pose.popPose();
        pose.translate(0, 6F / 16F, 2F / 16F);
        pose.rotateDegrees(Axis.XP, state.cover);
        pose.translate(0, -6F / 16F, -2F / 16F);
        draw(pose, collector, state.lightCoords, "mg15_light_cover");
        pose.popPose();
    }

    private static void draw(com.mojang.blaze3d.vertex.PoseStack pose, SubmitNodeCollector collector,
                             int light, String name) {
        var stack = new ItemStack(ObservationAiming.LIGHT_MG15.get());
        stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(ObservationAiming.ID, name));
        var model = new ItemStackRenderState();
        var mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForTopItem(model, stack, ItemDisplayContext.NONE, mc.level, mc.player, 0);
        model.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
    }
}
