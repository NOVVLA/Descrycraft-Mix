package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Only dispatch uses markId. Coordinates are resolved against the current server-side mark. */
public record DroneActionPayload(int action, int droneId, int markId) implements CustomPacketPayload {
    public DroneActionPayload(int action, int droneId) {
        this(action, droneId, 0);
    }

    public static final int ACTION_ENTER = 0;
    public static final int ACTION_EXIT = 1;
    public static final int ACTION_THROW = 2;
    public static final int ACTION_RECALL = 3;
    public static final int ACTION_INTERACT = 4;
    /** Commit the drone to a straight attack run. Only accepted from a drone fitted with a warhead. */
    public static final int ACTION_CHARGE = 5;
    /** Blow the warhead on the spot, without a run. Same module gate as {@link #ACTION_CHARGE}. */
    public static final int ACTION_DETONATE = 6;

    /** Toggle follow mode on the owner's drone. Needs no link and no drone id. */
    public static final int ACTION_FOLLOW = 7;
    public static final int ACTION_SPACING = 8;

    public static final int ACTION_MARK = 9;
    public static final int ACTION_SPOT = 10;
    public static final int ACTION_SCOUT = 11;
    public static final int ACTION_LURE = 12;
    public static final int ACTION_IMPACT = 13;
    public static final int ACTION_MODEL = 14;
    public static final int ACTION_PATROL = 15;
    public static final int ACTION_RELOAD = 16;
    public static final int ACTION_BAYONET = 17;
    public static final int ACTION_WIND = 18;
    public static final int ACTION_RELEASE = 19;
    public static final int ACTION_LOCK_TARGET = 20;

    public static final CustomPacketPayload.Type<DroneActionPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "drone_action"));

    public static final StreamCodec<ByteBuf, DroneActionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, DroneActionPayload::action,
                    ByteBufCodecs.VAR_INT, DroneActionPayload::droneId,
                    ByteBufCodecs.VAR_INT, DroneActionPayload::markId,
                    DroneActionPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
