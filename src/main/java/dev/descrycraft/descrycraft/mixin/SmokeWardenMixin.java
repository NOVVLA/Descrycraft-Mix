package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.server.SmokeAi;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Warden.class)
abstract class SmokeWardenMixin {
    @Inject(method = "canTargetEntity", at = @At("HEAD"), cancellable = true)
    private void descrycraft$target(Entity target, CallbackInfoReturnable<Boolean> result) {
        if (target instanceof Player player && SmokeAi.blocked((Warden) (Object) this, player)) {
            result.setReturnValue(false);
        }
    }

    @Inject(method = "setAttackTarget", at = @At("HEAD"), cancellable = true)
    private void descrycraft$attack(LivingEntity target, CallbackInfo ci) {
        if (SmokeAi.blocked((Warden) (Object) this, target)) ci.cancel();
    }
}
