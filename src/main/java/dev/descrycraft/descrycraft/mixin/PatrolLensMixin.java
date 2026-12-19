package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.client.PatrolScope;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class PatrolLensMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void descrycraft$startScope(CallbackInfo ci) {
        PatrolScope.startFrame();
    }

    @Inject(method = "render3dHud", at = @At("HEAD"))
    private void descrycraft$resolveScope(CallbackInfo ci) {
        PatrolScope.resolvedWorld();
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void descrycraft$lens(CallbackInfo ci) {
        PatrolScope.composite();
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void descrycraft$closeScope(CallbackInfo ci) {
        PatrolScope.release();
    }
}
