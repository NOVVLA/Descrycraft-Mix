package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.camera.Photograph;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Sent only on local interaction with the rear panel. Live view uses the normal client renderer. */
public record CameraAlbum(BlockPos pos, Direction facing, List<Photograph> frames, boolean append) implements CustomPacketPayload {
    public static final Type<CameraAlbum> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "camera_album"));
    public static final StreamCodec<ByteBuf, CameraAlbum> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CameraAlbum::pos, Direction.STREAM_CODEC, CameraAlbum::facing,
            ByteBufCodecs.fromCodec(Photograph.ALBUM), CameraAlbum::frames,
            ByteBufCodecs.BOOL, CameraAlbum::append, CameraAlbum::new);

    @Override public Type<CameraAlbum> type() { return TYPE; }
}
