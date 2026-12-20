package dev.flycraft.jetcombat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.descrycraft.descrycraft.client.DroneRenderState;
import dev.descrycraft.descrycraft.client.DroneRenderer;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.flycraft.jetcombat.client.JetFlightClient;
import dev.flycraft.jetcombat.client.JetRenderPose;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DroneRenderer.class)
abstract class JetRendererMixin {
    @Inject(method = "extractRenderState(Ldev/descrycraft/descrycraft/entity/ReconDroneEntity;Ldev/descrycraft/descrycraft/client/DroneRenderState;F)V",
            at = @At("TAIL"))
    private void jetcombat$extractPose(ReconDroneEntity drone, DroneRenderState state, float partialTick, CallbackInfo callback) {
        ((JetRenderPose) state).jetcombat$setPose(JetFlightClient.attitude(drone, partialTick));
    }

    @WrapOperation(method = "submit(Ldev/descrycraft/descrycraft/client/DroneRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V"))
    private void jetcombat$modelPose(PoseStack stack, Axis axis, float degrees, Operation<Void> original,
                                     DroneRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
                                     CameraRenderState camera) {
        var pose = ((JetRenderPose) state).jetcombat$getPose();
        if (pose == null) original.call(stack, axis, degrees);
        else if (axis == Axis.YP) stack.mulPose(new Matrix4f().rotation(pose));
    }
}
