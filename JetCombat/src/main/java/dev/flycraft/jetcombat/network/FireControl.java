package dev.flycraft.jetcombat.network;

import dev.flycraft.jetcombat.JetCombat;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record FireControl(int droneId, boolean firing) implements CustomPacketPayload {
    public static final Type<FireControl> TYPE = new Type<>(JetCombat.id("fire_control"));
    public static final StreamCodec<ByteBuf, FireControl> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FireControl::droneId,
            ByteBufCodecs.BOOL, FireControl::firing,
            FireControl::new);

    @Override
    public Type<FireControl> type() {
        return TYPE;
    }
}
