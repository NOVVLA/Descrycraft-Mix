package dev.descrycraft.aiming.network;

import dev.descrycraft.aiming.ObservationAiming;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record ScopeState(BlockPos pos, boolean active) implements CustomPacketPayload {
    public static final Type<ScopeState> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ObservationAiming.ID, "scope_state"));
    public static final StreamCodec<ByteBuf, ScopeState> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ScopeState::pos, ByteBufCodecs.BOOL, ScopeState::active, ScopeState::new);
    @Override public Type<ScopeState> type() { return TYPE; }
}
