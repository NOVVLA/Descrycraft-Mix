package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.server.SmokeAi;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DragonStrafePlayerPhase.class)
public interface SmokeStrafeMixin extends SmokeAi.DragonTarget {
    @Override
    @Accessor("attackTarget")
    LivingEntity descrycraft$target();
}
