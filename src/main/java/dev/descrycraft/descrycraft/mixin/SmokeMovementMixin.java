package dev.descrycraft.descrycraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.descrycraft.descrycraft.server.SmokeAi;
import dev.descrycraft.descrycraft.server.SmokeClouds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class SmokeMovementMixin {
    @Unique private boolean descrycraft$inSmoke;

    @Inject(method = "setPosRaw", at = @At("RETURN"))
    private void descrycraft$entered(double x, double y, double z, CallbackInfo ci) {
        if (!((Object) this instanceof ServerPlayer player)) return;
        ServerLevel level = player.level();
        boolean inside = SmokeClouds.inside(player);
        if (inside && !descrycraft$inSmoke) SmokeAi.refresh(level);
        descrycraft$inSmoke = inside;
    }

    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void descrycraft$hold(MoverType type, Vec3 delta, CallbackInfo ci) {
        if (type != MoverType.SELF || !((Object) this instanceof Mob mob)) return;
        if (SmokeClouds.inside(mob) || (mob.noPhysics && SmokeClouds.crosses(mob, delta))) {
            SmokeAi.hold(mob);
            ci.cancel();
        }
    }

    // Check the actual step after vanilla collision resolution, including steps up and
    // old paths that predate the cloud. Never teleport a mob back through a wall.
    @ModifyExpressionValue(method = "move", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 descrycraft$avoidSmoke(Vec3 step, MoverType type, Vec3 requested) {
        if (type == MoverType.SELF && (Object) this instanceof Mob mob && SmokeClouds.crosses(mob, step)) {
            SmokeAi.hold(mob);
            return Vec3.ZERO;
        }
        return step;
    }
}
