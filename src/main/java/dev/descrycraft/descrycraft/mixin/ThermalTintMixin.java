package dev.descrycraft.descrycraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.descrycraft.descrycraft.client.CameraScreen;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve alpha and shading. The vanilla hurt overlay gives even dark skins a warm floor. */
@Mixin(LivingEntityRenderer.class)
abstract class ThermalTintMixin {
    @ModifyExpressionValue(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;multiply(II)I"))
    private int descrycraft$thermalTint(int tint, LivingEntityRenderState state) {
        return Boolean.TRUE.equals(state.getRenderData(CameraScreen.THERMAL)) ? (tint & 0xFF000000) | 0x00FF0000 : tint;
    }
}
