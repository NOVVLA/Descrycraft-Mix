package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

public record ScanState(int id, List<AABB> planes) implements CustomPacketPayload {
    private static final StreamCodec<ByteBuf, AABB> BOX = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, b -> b.minX, ByteBufCodecs.DOUBLE, b -> b.minY,
            ByteBufCodecs.DOUBLE, b -> b.minZ, ByteBufCodecs.DOUBLE, b -> b.maxX,
            ByteBufCodecs.DOUBLE, b -> b.maxY, ByteBufCodecs.DOUBLE, b -> b.maxZ, AABB::new);
    public static final Type<ScanState> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "scan_state"));
    public static final StreamCodec<ByteBuf, ScanState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ScanState::id, BOX.apply(ByteBufCodecs.list(512)), ScanState::planes, ScanState::new);
    @Override public Type<ScanState> type() { return TYPE; }
}
