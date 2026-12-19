package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.camera.CameraArray;
import dev.descrycraft.descrycraft.firecontrol.FireControlEndpoint;
import dev.descrycraft.descrycraft.firecontrol.FireControlRegistry;
import dev.descrycraft.descrycraft.camera.Photograph;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Only the interacted camera shares photos. An empty lens list closes the viewer. */
public record CameraAlbum(BlockPos pos, Direction facing, List<Photograph> frames, boolean append,
                          List<BlockPos> lenses, boolean control, List<FireControlEndpoint> weapons) implements CustomPacketPayload {
    public static final Type<CameraAlbum> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "camera_album"));
    public static final StreamCodec<ByteBuf, CameraAlbum> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CameraAlbum::pos, Direction.STREAM_CODEC, CameraAlbum::facing,
            ByteBufCodecs.fromCodec(Photograph.ALBUM), CameraAlbum::frames,
            ByteBufCodecs.BOOL, CameraAlbum::append,
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(CameraArray.LIMIT)), CameraAlbum::lenses,
            ByteBufCodecs.BOOL, CameraAlbum::control,
            FireControlEndpoint.STREAM_CODEC.apply(ByteBufCodecs.list(FireControlRegistry.MAX_ENDPOINTS)),
            CameraAlbum::weapons, CameraAlbum::new);

    @Override public Type<CameraAlbum> type() { return TYPE; }
}
