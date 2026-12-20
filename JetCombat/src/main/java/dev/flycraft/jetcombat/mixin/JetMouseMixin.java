package dev.flycraft.jetcombat.mixin;

import dev.descrycraft.descrycraft.client.DroneController;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.flycraft.jetcombat.client.JetFlightClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DroneController.class)
abstract class JetMouseMixin {
    @Shadow private static boolean lookSeeded;
    @Unique private static boolean jetcombat$capturing;

    @Inject(method = "steerLook", at = @At("HEAD"), cancellable = true)
    private static void jetcombat$commandMouse(ReconDroneEntity drone, float yaw, float pitch, CallbackInfo callback) {
        if (JetFlightClient.captureMouse(drone, yaw, pitch)) {
            jetcombat$capturing = true;
            callback.cancel();
        } else if (jetcombat$capturing) {
            jetcombat$capturing = false;
            lookSeeded = false;
        }
    }
}
