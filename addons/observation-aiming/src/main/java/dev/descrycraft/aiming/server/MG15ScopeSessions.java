package dev.descrycraft.aiming.server;

import dev.descrycraft.aiming.block.AmmoSupplyEntity;
import dev.descrycraft.aiming.block.MG15Entity;
import dev.descrycraft.aiming.network.ScopeState;
import dev.descrycraft.aiming.ObservationAiming;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = ObservationAiming.ID)
public final class MG15ScopeSessions {
    private static final Map<UUID, BlockPos> ACTIVE = new HashMap<>();
    private MG15ScopeSessions() {}

    public static void toggle(ServerPlayer player, BlockPos pos) {
        if (pos.equals(ACTIVE.get(player.getUUID()))) {
            close(player);
            return;
        }
        if (!(player.level().getBlockEntity(pos) instanceof MG15Entity gun) || !authorized(player, gun)) return;
        ACTIVE.put(player.getUUID(), pos.immutable());
        PacketDistributor.sendToPlayer(player, new ScopeState(pos, true));
    }

    private static void close(ServerPlayer player) {
        var pos = ACTIVE.remove(player.getUUID());
        if (pos != null) PacketDistributor.sendToPlayer(player, new ScopeState(pos, false));
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var pos = ACTIVE.get(player.getUUID());
        if (pos != null && (!player.level().hasChunkAt(pos)
                || !(player.level().getBlockEntity(pos) instanceof MG15Entity gun)
                || !authorized(player, gun))) close(player);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) ACTIVE.remove(player.getUUID());
    }

    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) close(player);
    }

    private static boolean authorized(ServerPlayer player, MG15Entity gun) {
        var facing = gun.facing().getUnitVec3();
        return player.isAlive() && !player.isSpectator()
                && player.isWithinBlockInteractionRange(gun.getBlockPos(), .5)
                && player.getEyePosition().subtract(Vec3.atCenterOf(gun.getBlockPos())).dot(facing) < -.5;
    }

    public static void fire(ServerPlayer player, BlockPos pos, Vec3 target) {
        if (!pos.equals(ACTIVE.get(player.getUUID()))) return;
        if (!player.level().hasChunkAt(pos)
                || !(player.level().getBlockEntity(pos) instanceof MG15Entity gun) || !authorized(player, gun)) {
            close(player);
            return;
        }
        var feedPos = gun.feedPosition();
        if (!player.level().hasChunkAt(feedPos)
                || !(player.level().getBlockEntity(feedPos) instanceof AmmoSupplyEntity feed)) return;
        MG15FireControl.fire(player.level(), player, gun, feed, target);
    }
}
