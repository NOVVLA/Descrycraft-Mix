package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.entity.SurfaceSurvey;
import dev.descrycraft.descrycraft.registry.ModItems;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A bounded batch of observations. Basic survey samples never carry a surface altitude. */
public record GogglePayload(Identifier dimension, int id, BlockPos center, boolean enhanced,
                            List<Sample> samples, List<Integer> marks) implements CustomPacketPayload {
    public record Sample(BlockPos pos, int rgb, int offset) {
        public static final StreamCodec<ByteBuf, Sample> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Sample::pos, ByteBufCodecs.INT, Sample::rgb,
                ByteBufCodecs.INT, Sample::offset, Sample::new);

        // Nine bits per component retain both faces of a full block at 1/256 precision.
        private static int pack(double x) { return Math.clamp(Math.round(x * 256), 0, 256); }

        public static Sample of(BlockPos pos, int rgb, Vec3 hit, boolean forward) {
            if (pos.getY() == SurfaceSurvey.UNKNOWN) return new Sample(pos, rgb, -1);
            int offset = pack(hit.x - pos.getX()) | pack(hit.y - pos.getY()) << 9
                    | pack(hit.z - pos.getZ()) << 18 | (forward ? 1 << 27 : 0);
            return new Sample(pos, rgb, offset);
        }

        public boolean ground() { return offset == -1 || (offset & (1 << 27)) == 0; }

        public Vec3 point() {
            return Vec3.atLowerCornerOf(pos).add((offset & 511) / 256.0,
                    (offset >> 9 & 511) / 256.0, (offset >> 18 & 511) / 256.0);
        }
    }

    public static boolean worn(Player player) {
        return player != null && player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.FLIGHT_GOGGLES.get());
    }

    public static final Type<GogglePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "goggles"));
    public static final StreamCodec<ByteBuf, GogglePayload> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, GogglePayload::dimension, ByteBufCodecs.VAR_INT, GogglePayload::id,
            BlockPos.STREAM_CODEC, GogglePayload::center, ByteBufCodecs.BOOL, GogglePayload::enhanced,
            Sample.CODEC.apply(ByteBufCodecs.list(56)), GogglePayload::samples,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(32)), GogglePayload::marks, GogglePayload::new);

    @Override public Type<GogglePayload> type() { return TYPE; }
}
