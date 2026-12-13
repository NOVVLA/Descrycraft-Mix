package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.client.ChargeEffects;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
abstract class ChargeBlurMixin {
    @Shadow public abstract Identifier getTextureLocation(LivingEntityRenderState state);

    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void descrycraft$fade(LivingEntityRenderState state, boolean visible, boolean forceTransparent,
                                  boolean glowing, CallbackInfoReturnable<@Nullable RenderType> cir) {
        if (Boolean.TRUE.equals(state.getRenderData(ChargeEffects.FADED))) {
            cir.setReturnValue(RenderTypes.entityTranslucentCull(getTextureLocation(state)));
        }
    }

    @Inject(method = "getModelTint", at = @At("HEAD"), cancellable = true)
    private void descrycraft$alpha(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
        if (Boolean.TRUE.equals(state.getRenderData(ChargeEffects.FADED))) cir.setReturnValue(0x55FFFFFF);
    }

    @Inject(method = "shouldRenderLayers", at = @At("HEAD"), cancellable = true)
    private void descrycraft$fadeLayers(LivingEntityRenderState state, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(state.getRenderData(ChargeEffects.FADED))) cir.setReturnValue(false);
    }
}
