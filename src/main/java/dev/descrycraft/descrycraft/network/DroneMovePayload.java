package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> server: ordinary flight reports position. Jet flight uses only attitude and throttle input. */
public record DroneMovePayload(int droneId, double x, double y, double z, float yRot, float xRot, float roll,
                               byte throttleInput, byte verticalFov, byte aspect64)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<DroneMovePayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "drone_move"));

    /** Last two bytes describe the viewing cone, not the drone's movement or scan range. */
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
                buffer.writeByte(payload.verticalFov());
                buffer.writeByte(payload.aspect64());
            },
            buffer -> new DroneMovePayload(
                    ByteBufCodecs.VAR_INT.decode(buffer),
                    ByteBufCodecs.DOUBLE.decode(buffer),
                    ByteBufCodecs.DOUBLE.decode(buffer),
                    ByteBufCodecs.DOUBLE.decode(buffer),
                    ByteBufCodecs.FLOAT.decode(buffer),
                    ByteBufCodecs.FLOAT.decode(buffer),
                    ByteBufCodecs.FLOAT.decode(buffer), buffer.readByte(), buffer.readByte(), buffer.readByte()));

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
