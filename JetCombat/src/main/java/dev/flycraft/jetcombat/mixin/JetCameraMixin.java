package dev.flycraft.jetcombat.mixin;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.flycraft.jetcombat.client.JetFlightClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class JetCameraMixin {
    @Shadow private Entity entity;
    @Shadow @Final private Quaternionf rotation;
    @Shadow @Final private Vector3f forwards;
    @Shadow @Final private Vector3f up;
    @Shadow @Final private Vector3f left;
    @Shadow private int matrixPropertiesDirty;

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void jetcombat$physicalCamera(float partialTick, CallbackInfo callback) {
        if (!(entity instanceof ReconDroneEntity drone)) return;
        Quaternionf pose = JetFlightClient.localAttitude(drone, partialTick);
        if (pose == null) return;
        rotation.set(pose);
        rotation.transform(forwards.set(0, 0, -1));
        rotation.transform(up.set(0, 1, 0));
        rotation.transform(left.set(-1, 0, 0));
        matrixPropertiesDirty |= 3;
    }
}
