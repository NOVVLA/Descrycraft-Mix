package dev.flycraft.jetcombat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.flycraft.jetcombat.server.JetFlightServer;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ReconDroneEntity.class)
abstract class JetMotionMixin {
    @Shadow @Final private static EntityDataAccessor<Integer> THROTTLE;

    @Inject(method = "steerJet", at = @At("HEAD"), cancellable = true)
    private void jetcombat$keepPhysicalOrientation(float yaw, float pitch, int input, CallbackInfo callback) {
        ReconDroneEntity drone = (ReconDroneEntity) (Object) this;
        if (JetFlightServer.active(drone)) {
            if (Float.isFinite(yaw) && Float.isFinite(pitch)) {
                drone.getEntityData().set(THROTTLE, Math.clamp(drone.throttle() + Integer.signum(input), 0, 10));
            }
            callback.cancel();
        }
    }

    @ModifyArg(method = "serverTick", index = 1, at = @At(value = "INVOKE",
            target = "Ldev/descrycraft/descrycraft/entity/ReconDroneEntity;clampToLeash(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;D)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 jetcombat$physicalTarget(Vec3 original) {
        return JetFlightServer.replaceTarget((ReconDroneEntity) (Object) this, original);
    }

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
            target = "Ldev/descrycraft/descrycraft/entity/ReconDroneEntity;flyJet(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I)V"))
    private void jetcombat$preserveJetCollision(ReconDroneEntity drone, ServerLevel level, Vec3 step,
                                                 int power, Operation<Void> original) {
        if (!JetFlightServer.active(drone)) {
            original.call(drone, level, step, power);
            return;
        }
        Vec3 from = drone.position();
        // Zero-power P0 skips collision and movement. P1 glide uses its lowest wear tier.
        original.call(drone, level, step, Math.max(1, power));
        JetFlightServer.moved(drone, drone.position().subtract(from));
    }
}
