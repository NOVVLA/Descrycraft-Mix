package dev.descrycraft.aiming.network;

import dev.descrycraft.aiming.ObservationAiming;
import dev.descrycraft.aiming.server.MG15ScopeSessions;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record TrenchShot(BlockPos pos, boolean scoped, boolean leave) implements CustomPacketPayload {
    public static final Type<TrenchShot> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ObservationAiming.ID, "trench_shot"));
    public static final StreamCodec<ByteBuf, TrenchShot> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, TrenchShot::pos, ByteBufCodecs.BOOL, TrenchShot::scoped,
            ByteBufCodecs.BOOL, TrenchShot::leave, TrenchShot::new);
    public static void handle(TrenchShot packet, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) MG15ScopeSessions.fire(player, packet.pos(), packet.scoped(), packet.leave());
    }
    @Override public Type<TrenchShot> type() { return TYPE; }
}
