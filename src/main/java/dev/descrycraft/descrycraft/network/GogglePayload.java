package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.entity.SurfaceSurvey;
import dev.descrycraft.descrycraft.registry.ModItems;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A bounded batch of observations. Basic survey samples never carry a surface altitude. */
public record GogglePayload(Identifier dimension, int id, BlockPos center, boolean enhanced,
                            List<Sample> samples, List<Integer> marks, boolean gaussian,
                            List<Splat> splats) implements CustomPacketPayload {
    public static final int MAX_SPLATS = 768;

    // The low 27 bits use the same sub-block coordinates as a survey hit. No block IDs or colors.
    public record Splat(BlockPos pos, int packed, boolean solid, int entityId) {
        static final StreamCodec<ByteBuf, Splat> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Splat::pos, ByteBufCodecs.INT, Splat::packed,
                ByteBufCodecs.BOOL, Splat::solid, ByteBufCodecs.VAR_INT, Splat::entityId, Splat::new);

        public static Splat of(BlockPos pos, Vec3 point, Direction face, boolean full, boolean focused) {
            return of(pos, point, face, full, focused, full, -1);
        }

        public static Splat of(BlockPos pos, Vec3 point, Direction face, boolean full, boolean focused,
                               boolean solid, int entityId) {
            int normal = face == null ? 6 : face.get3DDataValue();
            return new Splat(pos, packOffset(pos, point) | normal << 27
                    | (full ? 1 << 30 : 0) | (focused ? 1 << 31 : 0), solid, entityId);
        }

        public int normal() { return (packed >>> 27) & 7; }
        public boolean living() { return normal() == 6; }
        public boolean full() { return (packed & (1 << 30)) != 0; }
        public boolean focused() { return packed < 0; }
        public Vec3 point() { return unpack(pos, packed); }
    }

    // Nine bits per component retain both faces of a full block at 1/256 precision.
    private static int pack(double x) { return Math.clamp(Math.round(x * 256), 0, 256); }

    private static int packOffset(BlockPos pos, Vec3 hit) {
        return pack(hit.x - pos.getX()) | pack(hit.y - pos.getY()) << 9 | pack(hit.z - pos.getZ()) << 18;
    }

    private static Vec3 unpack(BlockPos pos, int offset) {
        return Vec3.atLowerCornerOf(pos).add((offset & 511) / 256.0,
                (offset >> 9 & 511) / 256.0, (offset >> 18 & 511) / 256.0);
    }

    public record Sample(BlockPos pos, int rgb, int offset) {
        public static final StreamCodec<ByteBuf, Sample> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Sample::pos, ByteBufCodecs.INT, Sample::rgb,
                ByteBufCodecs.INT, Sample::offset, Sample::new);

        public static Sample of(BlockPos pos, int rgb, Vec3 hit, boolean forward) {
            if (pos.getY() == SurfaceSurvey.UNKNOWN) return new Sample(pos, rgb, -1);
            int offset = packOffset(pos, hit) | (forward ? 1 << 27 : 0);
            return new Sample(pos, rgb, offset);
        }

        public boolean ground() { return offset == -1 || (offset & (1 << 27)) == 0; }

        public Vec3 point() {
            return unpack(pos, offset);
        }
    }

    public static boolean worn(Player player) {
        if (player == null) return false;
        var helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        return helmet.is(ModItems.FLIGHT_GOGGLES.get()) && (!dev.descrycraft.descrycraft.power.Power.enabled()
                || dev.descrycraft.descrycraft.power.Power.stored(helmet) > 0);
    }

    public static final Type<GogglePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "goggles"));
    public static final StreamCodec<ByteBuf, GogglePayload> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, GogglePayload::dimension, ByteBufCodecs.VAR_INT, GogglePayload::id,
            BlockPos.STREAM_CODEC, GogglePayload::center, ByteBufCodecs.BOOL, GogglePayload::enhanced,
            Sample.CODEC.apply(ByteBufCodecs.list(56)), GogglePayload::samples,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(32)), GogglePayload::marks,
            ByteBufCodecs.BOOL, GogglePayload::gaussian,
            Splat.CODEC.apply(ByteBufCodecs.list(MAX_SPLATS)), GogglePayload::splats, GogglePayload::new);

    @Override public Type<GogglePayload> type() { return TYPE; }
}
