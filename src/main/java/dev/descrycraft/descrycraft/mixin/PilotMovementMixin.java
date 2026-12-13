package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.client.DroneController;
import dev.descrycraft.descrycraft.client.BayonetOverlay;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class PilotMovementMixin {
    // Guard before collision resolution, not in ClientTickEvent.Post after position packets.
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void descrycraft$waitForFloor(MoverType type, Vec3 delta, CallbackInfo ci) {
        var player = (LocalPlayer) (Object) this;
        if (type == MoverType.SELF && (BayonetOverlay.holdMovement(player) || DroneController.waitForTerrain(player))) {
            player.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
        }
    }
}
