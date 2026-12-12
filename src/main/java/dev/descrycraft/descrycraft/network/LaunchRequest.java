package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.block.LaunchBox;
import dev.descrycraft.descrycraft.item.RemoteItem;
import dev.descrycraft.descrycraft.registry.ModItems;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record LaunchRequest(BlockPos pos, boolean all) implements CustomPacketPayload {
    public static final Type<LaunchRequest> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "launch_box"));
    public static final StreamCodec<ByteBuf, LaunchRequest> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LaunchRequest::pos, ByteBufCodecs.BOOL, LaunchRequest::all, LaunchRequest::new);

    static boolean authorized(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && player.isHolding(ModItems.REMOTE.get());
    }

    static void handle(LaunchRequest request, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || !authorized(player)) return;
        var level = player.level();
        if (!level.hasChunkAt(request.pos) || !(level.getBlockEntity(request.pos) instanceof LaunchBox box)) return;
        int count = box.launch(player, request.all);
        player.sendOverlayMessage(Component.translatable(count == 0 ? "fleet.descrycraft.failed" : "fleet.descrycraft.launched", count));
        RemoteItem.open(player);
    }

    @Override
    public Type<LaunchRequest> type() { return TYPE; }
}
