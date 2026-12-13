package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Server-wide charge moments that are not tied to the attacker's selected slot. */
public record BayonetEvent(int kind, int actor, Vec3 point) implements CustomPacketPayload {
    public static final int IMPACT = 1;
    public static final int EMERGENCY = 2;
    public static final int FOCUS = 3;
    public static final int LOCKED = 4;
    public static final int RELOAD = 5;
    public static final Type<BayonetEvent> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "bayonet_event"));
    public static final StreamCodec<ByteBuf, BayonetEvent> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BayonetEvent::kind,
            ByteBufCodecs.VAR_INT, BayonetEvent::actor,
            Vec3.STREAM_CODEC, BayonetEvent::point,
            BayonetEvent::new);

    @Override
    public Type<BayonetEvent> type() {
        return TYPE;
    }
}
