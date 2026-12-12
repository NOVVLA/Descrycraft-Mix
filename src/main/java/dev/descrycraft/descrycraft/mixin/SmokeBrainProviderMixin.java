package dev.descrycraft.descrycraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.descrycraft.descrycraft.server.SmokeAi;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Brain.Provider.class)
abstract class SmokeBrainProviderMixin {
    @ModifyReturnValue(method = "makeBrain", at = @At("RETURN"))
    private Brain<?> descrycraft$bindOwner(Brain<?> brain, LivingEntity body) {
        if (body instanceof Mob mob) ((SmokeAi.BrainOwner) brain).descrycraft$bind(mob);
        return brain;
    }
}
