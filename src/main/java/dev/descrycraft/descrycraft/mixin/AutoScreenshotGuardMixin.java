package dev.descrycraft.descrycraft.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class AutoScreenshotGuardMixin {
    @Shadow private boolean hasWorldScreenshot;

    @Inject(method = "tryTakeScreenshotIfNeeded", at = @At("HEAD"), cancellable = true)
    private void descrycraft$guardIrisScreenshot(CallbackInfo ci) {
        if (ModList.get().isLoaded("iris")) {
            // Iris 1.12.3 + 26.3 can leave the main color attachment in a state where
            // Screenshot.copyTextureToBuffer throws GL_INVALID_OPERATION. A missing preview
            // is preferable to crashing during the first world entry; normal screenshots remain.
            hasWorldScreenshot = true;
            ci.cancel();
        }
    }
}
