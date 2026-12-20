package dev.flycraft.jetcombat.network;

import dev.flycraft.jetcombat.JetCombat;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record WeaponStatus(int droneId, int heat, boolean overheated, boolean fired, boolean hit) implements CustomPacketPayload {
    public static final Type<WeaponStatus> TYPE = new Type<>(JetCombat.id("weapon_status"));
    public static final StreamCodec<ByteBuf, WeaponStatus> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WeaponStatus::droneId,
            ByteBufCodecs.VAR_INT, WeaponStatus::heat,
            ByteBufCodecs.BOOL, WeaponStatus::overheated,
            ByteBufCodecs.BOOL, WeaponStatus::fired,
            ByteBufCodecs.BOOL, WeaponStatus::hit,
            WeaponStatus::new);

    @Override
    public Type<WeaponStatus> type() {
        return TYPE;
    }
}
