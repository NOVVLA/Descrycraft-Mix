package dev.flycraft.jetcombat.network;

import dev.flycraft.jetcombat.JetCombat;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public record FlightInput(int droneId, boolean enabled, Vec3 aim, byte roll, byte rudder, boolean vectoring)
        implements CustomPacketPayload {
    public static final Type<FlightInput> TYPE = new Type<>(JetCombat.id("flight_input"));
    public static final StreamCodec<ByteBuf, FlightInput> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FlightInput::droneId,
            ByteBufCodecs.BOOL, FlightInput::enabled,
            Vec3.STREAM_CODEC, FlightInput::aim,
            ByteBufCodecs.BYTE, FlightInput::roll,
            ByteBufCodecs.BYTE, FlightInput::rudder,
            ByteBufCodecs.BOOL, FlightInput::vectoring,
            FlightInput::new);

    @Override
    public Type<FlightInput> type() { return TYPE; }
}
