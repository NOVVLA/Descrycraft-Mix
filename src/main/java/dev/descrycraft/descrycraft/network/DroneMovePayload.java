package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> server: ordinary flight reports position. Jet flight uses only attitude and throttle input. */
public record DroneMovePayload(int droneId, double x, double y, double z, float yRot, float xRot, float roll, byte throttleInput)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<DroneMovePayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "drone_move"));

    /**
     * Written out by hand rather than with {@code StreamCodec.composite}.
     *
     * <p>{@code composite} stops at six pairs, and throttle input is the eighth field on this packet.
     * Sending it separately would cost a whole extra payload type - a registration, a handler and a
     * class - for one byte that belongs to exactly the same tick as the rest of this message, so
     * the codec is spelled out instead. The field order is the wire format, and it matches the
     * record's own parameter order.
     */
    public static final StreamCodec<ByteBuf, DroneMovePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                ByteBufCodecs.VAR_INT.encode(buffer, payload.droneId());
                ByteBufCodecs.DOUBLE.encode(buffer, payload.x());
                ByteBufCodecs.DOUBLE.encode(buffer, payload.y());
                ByteBufCodecs.DOUBLE.encode(buffer, payload.z());
                ByteBufCodecs.FLOAT.encode(buffer, payload.yRot());
                ByteBufCodecs.FLOAT.encode(buffer, payload.xRot());
                ByteBufCodecs.FLOAT.encode(buffer, payload.roll());
                buffer.writeByte(payload.throttleInput());
            },
            buffer -> new DroneMovePayload(
                    ByteBufCodecs.VAR_INT.decode(buffer),
                    ByteBufCodecs.DOUBLE.decode(buffer),
                    ByteBufCodecs.DOUBLE.decode(buffer),
                    ByteBufCodecs.DOUBLE.decode(buffer),
                    ByteBufCodecs.FLOAT.decode(buffer),
                    ByteBufCodecs.FLOAT.decode(buffer),
                    ByteBufCodecs.FLOAT.decode(buffer), buffer.readByte()));

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
