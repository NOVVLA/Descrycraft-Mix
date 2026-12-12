package dev.descrycraft.descrycraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.descrycraft.descrycraft.entity.BroadcastView;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerChunkSender.class)
abstract class PlayerChunkSenderMixin {
    @ModifyExpressionValue(method = "sendNextChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"))
    private ChunkPos descrycraft$view(ChunkPos body, ServerPlayer player) {
        return BroadcastView.center(player, body);
    }
}
