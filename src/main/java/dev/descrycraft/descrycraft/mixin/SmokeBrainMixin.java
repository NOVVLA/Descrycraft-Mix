package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.server.SmokeAi;
import dev.descrycraft.descrycraft.server.SmokeClouds;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Retaliation and alerts from other mobs can write directly, bypassing StartAttacking. */
@Mixin(Brain.class)
abstract class SmokeBrainMixin implements SmokeAi.BrainOwner {
    @Unique private Mob descrycraft$owner;

    @Override
    public void descrycraft$bind(Mob owner) {
        descrycraft$owner = owner;
    }

    @Unique
    private boolean descrycraft$blocked(MemoryModuleType<?> type, Object value) {
        return (type == MemoryModuleType.ATTACK_TARGET || type == MemoryModuleType.ROAR_TARGET)
                && value instanceof Player player && (SmokeClouds.inside(player)
                || descrycraft$owner != null && SmokeClouds.inside(descrycraft$owner));
    }

    @Inject(method = "setMemoryInternal(Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;Ljava/lang/Object;)V",
            at = @At("HEAD"), cancellable = true)
    private void descrycraft$target(MemoryModuleType<?> type, Object value, CallbackInfo ci) {
        if (descrycraft$blocked(type, value)) ci.cancel();
    }

    @Inject(method = "setMemoryInternal(Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;Ljava/lang/Object;J)V",
            at = @At("HEAD"), cancellable = true)
    private void descrycraft$timedTarget(MemoryModuleType<?> type, Object value, long ttl, CallbackInfo ci) {
        if (descrycraft$blocked(type, value)) ci.cancel();
    }
}
