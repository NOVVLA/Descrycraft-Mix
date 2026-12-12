package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.camera.FieldCamera;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record CameraClose(BlockPos pos) implements CustomPacketPayload {
    public static final Type<CameraClose> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "camera_close"));
    public static final StreamCodec<ByteBuf, CameraClose> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CameraClose::pos, CameraClose::new);

    static void handle(CameraClose request, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && player.isWithinBlockInteractionRange(request.pos, 1)
                && player.level().hasChunkAt(request.pos)
                && player.level().getBlockEntity(request.pos) instanceof FieldCamera camera) camera.close(player);
    }

    @Override public Type<CameraClose> type() { return TYPE; }
}
