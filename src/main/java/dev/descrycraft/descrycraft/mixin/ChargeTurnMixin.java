package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.client.BayonetOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class ChargeTurnMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void descrycraft$chargeTurn(double x, double y, CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player && Minecraft.getInstance().player == player
                && BayonetOverlay.turnInput(player, x, y)) ci.cancel();
    }
}
