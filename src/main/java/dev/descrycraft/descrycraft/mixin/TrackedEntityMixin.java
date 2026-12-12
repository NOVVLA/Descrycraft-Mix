package dev.descrycraft.descrycraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.descrycraft.descrycraft.entity.BroadcastView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class TrackedEntityMixin {
    @Shadow @Final private Entity entity;

    // Keep the camera paired while its next terrain packet is waiting in the chunk sender.
    @ModifyExpressionValue(method = "updatePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;isChunkTracked(Lnet/minecraft/server/level/ServerPlayer;II)Z"))
    private boolean descrycraft$camera(boolean tracked, ServerPlayer player) {
        return tracked || BroadcastView.isCamera(player, entity);
    }

    @ModifyExpressionValue(method = "updatePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 descrycraft$view(Vec3 body, ServerPlayer player) {
        return BroadcastView.position(player, body);
    }
}
