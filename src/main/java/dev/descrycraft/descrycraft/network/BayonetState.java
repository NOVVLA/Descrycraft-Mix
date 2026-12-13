package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public record BayonetState(int slot, int phase, Vec3 point) implements CustomPacketPayload {
    public static final int IDLE = 0, FIT = 1, REMOVE = 2, WIND = 3, RUN = 4, HIT = 5;
    public static final int LAST_WIND = 6;
    public static final int FIT_TIME = 24, WIND_TIME = 10, HIT_TIME = 13;
    public static final int LAST_WIND_TIME = 4;
    public static final Type<BayonetState> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "bayonet"));
    public static final StreamCodec<ByteBuf, BayonetState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BayonetState::slot, ByteBufCodecs.VAR_INT, BayonetState::phase,
            Vec3.STREAM_CODEC, BayonetState::point, BayonetState::new);
    @Override public Type<BayonetState> type() { return TYPE; }
}
