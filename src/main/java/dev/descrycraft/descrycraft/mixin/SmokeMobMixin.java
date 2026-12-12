package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.server.SmokeAi;
import dev.descrycraft.descrycraft.server.SmokeClouds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class SmokeMobMixin {
    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void descrycraft$lostSight(LivingEntity target, CallbackInfoReturnable<Boolean> result) {
        if (SmokeAi.blocked((Mob) (Object) this, target)) result.setReturnValue(false);
    }

    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void descrycraft$pauseAi(CallbackInfo ci) {
        Mob mob = (Mob) (Object) this;
        if (SmokeClouds.inside(mob)) {
            SmokeAi.hold(mob);
            ci.cancel();
        }
    }
}
