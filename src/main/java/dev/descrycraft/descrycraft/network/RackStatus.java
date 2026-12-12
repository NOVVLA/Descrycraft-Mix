package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record RackStatus(boolean ready) implements CustomPacketPayload {
    public static final Type<RackStatus> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "rack_status"));
    public static final StreamCodec<ByteBuf, RackStatus> STREAM_CODEC =
            ByteBufCodecs.BOOL.map(RackStatus::new, RackStatus::ready);
    @Override public Type<RackStatus> type() { return TYPE; }
}
