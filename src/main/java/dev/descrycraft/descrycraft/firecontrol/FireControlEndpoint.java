package dev.descrycraft.descrycraft.firecontrol;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

public record FireControlEndpoint(Identifier provider, BlockPos pos, int rounds, int capacity) {
    public boolean sameGun(FireControlEndpoint other) {
        return provider.equals(other.provider) && pos.equals(other.pos);
    }

    public static final StreamCodec<ByteBuf, FireControlEndpoint> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, FireControlEndpoint::provider,
            BlockPos.STREAM_CODEC, FireControlEndpoint::pos,
            ByteBufCodecs.VAR_INT, FireControlEndpoint::rounds,
            ByteBufCodecs.VAR_INT, FireControlEndpoint::capacity,
            FireControlEndpoint::new);
}
