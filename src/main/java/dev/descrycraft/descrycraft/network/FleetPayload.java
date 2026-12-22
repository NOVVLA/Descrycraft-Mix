package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.entity.SurfaceSurvey;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public record FleetPayload(List<Entry> entries, BlockPos box, int stored) implements CustomPacketPayload {
    public FleetPayload(List<Entry> entries) {
        this(entries, BlockPos.ZERO, -1);
    }

    public record Entry(int id, BlockPos pos, boolean attack, int health, int battery, boolean reachable, int leader, int spacing,
                        int modules, int off, int jetWear, int capacity, int scanOptions, SurfaceSurvey.Log survey) {
        public static Entry of(ReconDroneEntity drone, ServerPlayer owner) {
            return new Entry(drone.getId(), drone.blockPosition(), drone.isAttackDrone(),
                    (int) Math.ceil(drone.getHealth()), drone.batteryCharge(),
                    drone.linkable(owner), drone.swarm.leaderId(), drone.swarm.spacing(),
                    drone.getModules(), drone.getModulesOff(), drone.jetWear(),
                    drone.getBattery().getItem() instanceof dev.descrycraft.descrycraft.item.BatteryItem b ? b.capacity() : 0,
                    drone.scanOptions(), drone.survey.snapshot());
        }

        static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Entry::id, BlockPos.STREAM_CODEC, Entry::pos,
                ByteBufCodecs.BOOL, Entry::attack, ByteBufCodecs.VAR_INT, Entry::health,
                ByteBufCodecs.VAR_INT, Entry::battery, ByteBufCodecs.BOOL, Entry::reachable,
                ByteBufCodecs.VAR_INT, Entry::leader, ByteBufCodecs.VAR_INT, Entry::spacing,
                ByteBufCodecs.VAR_INT, Entry::modules, ByteBufCodecs.VAR_INT, Entry::off,
                ByteBufCodecs.VAR_INT, Entry::jetWear, ByteBufCodecs.VAR_INT, Entry::capacity,
                ByteBufCodecs.VAR_INT, Entry::scanOptions,
                ByteBufCodecs.fromCodec(SurfaceSurvey.Log.CODEC), Entry::survey, Entry::new);
    }

    public static final Type<FleetPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "fleet"));
    public static final StreamCodec<ByteBuf, FleetPayload> STREAM_CODEC =
            StreamCodec.composite(Entry.CODEC.apply(ByteBufCodecs.list(8)), FleetPayload::entries,
                    BlockPos.STREAM_CODEC, FleetPayload::box, ByteBufCodecs.VAR_INT, FleetPayload::stored, FleetPayload::new);

    @Override
    public Type<FleetPayload> type() {
        return TYPE;
    }
}
