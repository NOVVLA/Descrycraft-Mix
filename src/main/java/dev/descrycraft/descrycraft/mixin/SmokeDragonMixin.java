package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.server.SmokeAi;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnderDragon.class)
abstract class SmokeDragonMixin {
    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void descrycraft$lostSight(LivingEntity target, CallbackInfoReturnable<Boolean> result) {
        if (SmokeAi.blocked((EnderDragon) (Object) this, target)) result.setReturnValue(false);
    }
}
