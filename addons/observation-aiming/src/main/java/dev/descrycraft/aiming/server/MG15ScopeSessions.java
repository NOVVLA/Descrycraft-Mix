package dev.descrycraft.aiming.server;

import dev.descrycraft.aiming.block.AmmoSupplyEntity;
import dev.descrycraft.aiming.block.MG15Entity;
import dev.descrycraft.aiming.network.ScopeState;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MG15ScopeSessions {
    private static final Map<UUID, BlockPos> ACTIVE = new HashMap<>();
    private MG15ScopeSessions() {}

    public static void toggle(ServerPlayer player, BlockPos pos) {
        if (pos.equals(ACTIVE.get(player.getUUID()))) {
            ACTIVE.remove(player.getUUID());
            PacketDistributor.sendToPlayer(player, new ScopeState(pos, false));
            return;
        }
        if (!(player.level().getBlockEntity(pos) instanceof MG15Entity gun) || !authorized(player, gun)) return;
        ACTIVE.put(player.getUUID(), pos.immutable());
        PacketDistributor.sendToPlayer(player, new ScopeState(pos, true));
    }

    private static boolean authorized(ServerPlayer player, MG15Entity gun) {
        var facing = gun.facing().getUnitVec3();
        return player.isAlive() && !player.isSpectator()
                && player.isWithinBlockInteractionRange(gun.getBlockPos(), .5)
                && player.getEyePosition().subtract(Vec3.atCenterOf(gun.getBlockPos())).dot(facing) < -.5;
    }

    public static void fire(ServerPlayer player, BlockPos pos, Vec3 target) {
        if (!pos.equals(ACTIVE.get(player.getUUID())) || !player.level().hasChunkAt(pos)
                || !(player.level().getBlockEntity(pos) instanceof MG15Entity gun) || !authorized(player, gun)) {
            ACTIVE.remove(player.getUUID());
            return;
        }
        var feedPos = gun.feedPosition();
        if (!player.level().hasChunkAt(feedPos)
                || !(player.level().getBlockEntity(feedPos) instanceof AmmoSupplyEntity feed)) return;
        MG15FireControl.fire(player.level(), player, gun, feed, target);
    }
}
