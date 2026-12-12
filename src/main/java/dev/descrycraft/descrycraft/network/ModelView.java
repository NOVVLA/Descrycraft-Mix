package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public record ModelView(int drone, Vec3 point, List<Integer> mobs) implements CustomPacketPayload {
    public static final Type<ModelView> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "model_view"));
    public static final StreamCodec<ByteBuf, ModelView> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ModelView::drone, Vec3.STREAM_CODEC, ModelView::point,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), ModelView::mobs, ModelView::new);
    @Override public Type<ModelView> type() { return TYPE; }
}
