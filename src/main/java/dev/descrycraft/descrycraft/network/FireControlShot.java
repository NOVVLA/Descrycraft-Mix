package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.camera.FieldCamera;
import dev.descrycraft.descrycraft.firecontrol.FireControlEndpoint;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record FireControlShot(BlockPos camera, FireControlEndpoint endpoint, BlockPos eye, Vec3 target) implements CustomPacketPayload {
    public static final Type<FireControlShot> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "fire_control_shot"));
    public static final StreamCodec<ByteBuf, FireControlShot> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, FireControlShot::camera,
            FireControlEndpoint.STREAM_CODEC, FireControlShot::endpoint,
            BlockPos.STREAM_CODEC, FireControlShot::eye,
            Vec3.STREAM_CODEC, FireControlShot::target,
            FireControlShot::new);

    public static void handle(FireControlShot request, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && !player.isSpectator()
                && player.level().hasChunkAt(request.camera())
                && player.isWithinBlockInteractionRange(request.camera(), 0.5)
                && player.level().getBlockEntity(request.camera()) instanceof FieldCamera camera) {
            camera.fire(player, request.endpoint(), request.eye(), request.target());
        }
    }

    @Override public Type<FireControlShot> type() { return TYPE; }
}
