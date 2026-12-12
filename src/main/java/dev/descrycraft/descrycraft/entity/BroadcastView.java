package dev.descrycraft.descrycraft.entity;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Server thread only. Change the view origin without moving the player or their simulation centre. */
public final class BroadcastView {
    private static final Map<ServerPlayer, ReconDroneEntity> ACTIVE = new IdentityHashMap<>();

    private BroadcastView() {}

    static void refresh(ServerPlayer pilot, ReconDroneEntity drone) {
        boolean first = ACTIVE.put(pilot, drone) != drone;
        var chunks = pilot.level().getChunkSource();
        // Timed vanilla tickets expire even if a player disconnects during a dimension change.
        if (first || drone.tickCount % 5 == 0) {
            chunks.addTicketWithRadius(TicketType.ENDER_PEARL, drone.chunkPosition(), 3);
            chunks.addTicketWithRadius(TicketType.PLAYER_SPAWN, drone.chunkPosition(), 5);
        }
    }

    static void end(ReconDroneEntity drone) {
        ACTIVE.values().removeIf(value -> value == drone);
    }

    private static ReconDroneEntity active(ServerPlayer player) {
        var drone = ACTIVE.get(player);
        return drone != null && !drone.isRemoved() && drone.level() == player.level()
                && drone.isPilotedBy(player) ? drone : null;
    }

    public static boolean isCamera(ServerPlayer player, net.minecraft.world.entity.Entity entity) {
        return active(player) == entity;
    }

    public static ChunkPos center(ServerPlayer player, ChunkPos body) {
        var drone = active(player);
        return drone == null ? body : drone.chunkPosition();
    }

    public static Vec3 position(ServerPlayer player, Vec3 body) {
        var drone = active(player);
        return drone == null ? body : drone.position();
    }
}
