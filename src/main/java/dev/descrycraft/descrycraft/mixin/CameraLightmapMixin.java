package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.client.CameraScreen;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
abstract class CameraLightmapMixin {
    @Shadow private boolean needsUpdate;
    @Unique private boolean descrycraft$night;

    // Refresh on both transitions, including closing the viewer between game ticks.
    @Inject(method = "extract", at = @At("HEAD"))
    private void descrycraft$mode(LightmapRenderState state, float partial, CallbackInfo ci) {
        boolean night = CameraScreen.live() != null && !CameraScreen.thermal();
        if (night != descrycraft$night) needsUpdate = true;
        descrycraft$night = night;
    }

    @Inject(method = "extract", at = @At("TAIL"))
    private void descrycraft$nightVision(LightmapRenderState state, float partial, CallbackInfo ci) {
        if (descrycraft$night) state.nightVisionEffectIntensity = 1;
    }
}
