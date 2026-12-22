package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.item.DroneModules;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ScanRequest(int id, int options) implements CustomPacketPayload {
    public static final Type<ScanRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "scan_options"));
    public static final StreamCodec<ByteBuf, ScanRequest> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ScanRequest::id, ByteBufCodecs.VAR_INT, ScanRequest::options, ScanRequest::new);
    public static void handle(ScanRequest request, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && !player.isSpectator()
                && player.level().getEntity(request.id()) instanceof ReconDroneEntity drone
                && drone.isOwnedBy(player) && !drone.isDestroyed()
                && DroneModules.has(drone.getModules(), DroneModules.GAUSSIAN)
                && drone.distanceToSqr(player) <= drone.linkRange() * drone.linkRange()) {
            drone.setScanOptions(request.options());
            dev.descrycraft.descrycraft.item.RemoteItem.open(player);
        }
    }
    @Override public Type<ScanRequest> type() { return TYPE; }
}
