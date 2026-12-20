package dev.descrycraft.aiming.client;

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
import com.mojang.math.Axis;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class MG15Renderer implements BlockEntityRenderer<MG15Entity, MG15Renderer.State> {
    static final class State extends BlockEntityRenderState {
        float bolt, cover;
        float rotation;
    }

    public MG15Renderer(BlockEntityRendererProvider.Context context) {}
    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(MG15Entity gun, State state, float partial,
            Vec3 cameraPosition, ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(gun, state, partial, cameraPosition, breakProgress);
        state.rotation = -gun.facing().toYRot();
        float cycle = gun.getLevel() == null || gun.lastShot() < 0 ? 0
                : gun.getLevel().getGameTime() + partial - gun.lastShot();
        state.bolt = cycle >= 0 && cycle < 2 ? (float) Math.sin(cycle * Math.PI / 2) * 2.4F : 0;
        state.cover = cycle >= 0 && cycle < .5F ? (float) Math.sin(cycle * Math.PI * 2) * 9 : 0;
    }

    @Override public void submit(State state, com.mojang.blaze3d.vertex.PoseStack pose,
            SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        pose.scale(1F / 16, 1F / 16, 1F / 16);
        pose.translate(8, 0, 8);
        pose.rotateDegrees(Axis.YP, state.rotation);
        pose.translate(-8, 0, -8);
        draw(pose, collector, state.lightCoords, "mg15_trench_body");
        pose.pushPose();
        pose.translate(0, 0, state.bolt);
        draw(pose, collector, state.lightCoords, "mg15_trench_bolt");
        draw(pose, collector, state.lightCoords, "mg15_trench_handle");
        pose.popPose();
        pose.pushPose();
        pose.translate(0, 14, 20);
        pose.rotateDegrees(Axis.XP, state.cover);
        pose.translate(0, -14, -20);
        draw(pose, collector, state.lightCoords, "mg15_trench_cover");
        pose.popPose();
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
