package dev.flycraft.jetcombat.network;

import dev.flycraft.jetcombat.JetCombat;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionfc;

public record FlightSnapshot(int droneId, int tick, boolean enabled, Quaternionfc attitude, Vec3 velocity)
        implements CustomPacketPayload {
    public static final Type<FlightSnapshot> TYPE = new Type<>(JetCombat.id("flight_snapshot"));
    public static final StreamCodec<ByteBuf, FlightSnapshot> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FlightSnapshot::droneId,
            ByteBufCodecs.VAR_INT, FlightSnapshot::tick,
            ByteBufCodecs.BOOL, FlightSnapshot::enabled,
            ByteBufCodecs.QUATERNIONF, FlightSnapshot::attitude,
            Vec3.STREAM_CODEC, FlightSnapshot::velocity,
            FlightSnapshot::new);

    @Override
    public Type<FlightSnapshot> type() { return TYPE; }
}
