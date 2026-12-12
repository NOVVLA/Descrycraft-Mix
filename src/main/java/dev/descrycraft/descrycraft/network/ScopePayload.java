package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.Descrycraft;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Shared overlay, independent of any drone, surveyed tiles or entity tracking distance. */
public record ScopePayload(Identifier dimension, List<Waypoint> points, List<Contact> contacts)
        implements CustomPacketPayload {
    public static final int LIMIT = 64;
    public static final int POINTS = 16;
    public record Waypoint(int id, BlockPos pos, String name) {
        static final StreamCodec<ByteBuf, Waypoint> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Waypoint::id, BlockPos.STREAM_CODEC, Waypoint::pos,
                ByteBufCodecs.STRING_UTF8, Waypoint::name, Waypoint::new);
    }

    public record Contact(int id, BlockPos pos) {
        static final StreamCodec<ByteBuf, Contact> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Contact::id, BlockPos.STREAM_CODEC, Contact::pos, Contact::new);
    }

    public static final Type<ScopePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "scope"));
    public static final StreamCodec<ByteBuf, ScopePayload> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, ScopePayload::dimension,
            Waypoint.CODEC.apply(ByteBufCodecs.list(POINTS)), ScopePayload::points,
            Contact.CODEC.apply(ByteBufCodecs.list(LIMIT)), ScopePayload::contacts, ScopePayload::new);

    @Override public Type<ScopePayload> type() { return TYPE; }
}
