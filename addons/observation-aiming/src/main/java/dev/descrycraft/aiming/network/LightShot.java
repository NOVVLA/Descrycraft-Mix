package dev.descrycraft.aiming.network;

import dev.descrycraft.aiming.ObservationAiming;
import dev.descrycraft.aiming.item.LightMG15Item;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record LightShot() implements CustomPacketPayload {
    public static final Type<LightShot> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(ObservationAiming.ID, "light_shot"));
    public static final StreamCodec<ByteBuf, LightShot> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> {}, buf -> new LightShot());
    public static void handle(LightShot packet, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) LightMG15Item.shoot(player);
    }
    @Override public Type<LightShot> type() { return TYPE; }
}
