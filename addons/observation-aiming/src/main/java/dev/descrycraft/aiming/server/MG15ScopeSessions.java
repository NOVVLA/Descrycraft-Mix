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
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = ObservationAiming.ID)
public final class MG15ScopeSessions {
    private static final Map<UUID, Seat> ACTIVE = new HashMap<>();
    private record Seat(ServerLevel level, MG15Entity gun, Vec3 feet) {}
    private MG15ScopeSessions() {}

    public static void toggle(ServerPlayer player, BlockPos pos) {
        if (ACTIVE.containsKey(player.getUUID()) || player.isPassenger() || player.isSleeping()
                || player.isSpectator() || !player.isAlive() || player.getForcedPose() != null
                || !player.isWithinBlockInteractionRange(pos, 1.5)) return;
        var level = player.level();
        if (!(level.getBlockEntity(pos) instanceof MG15Entity gun) || gun.operator() != -1) return;
        Vec3 feet = Vec3.atBottomCenterOf(pos).subtract(gun.facing().getUnitVec3().scale(.91));
        var space = new AABB(feet.add(-.3, .001, -.3), feet.add(.3, 1.8, .3));
        if (!level.noCollision(player, space) || level.noCollision(player, space.move(0, -.05, 0))
                || !level.getWorldBorder().isWithinBounds(BlockPos.containing(feet))) return;
        player.stopUsingItem();
        player.teleportTo(feet.x, feet.y, feet.z);
        player.setYRot(gun.facing().toYRot());
        player.setXRot(0);
        player.setForcedPose(Pose.SWIMMING);
        player.setPose(Pose.SWIMMING);
        ACTIVE.put(player.getUUID(), new Seat(level, gun, feet));
        gun.operator(player.getId());
        PacketDistributor.sendToPlayer(player, new ScopeState(pos, true));
    }

    private static void close(ServerPlayer player) {
        var seat = ACTIVE.remove(player.getUUID());
        if (seat == null) return;
        if (!seat.gun.isRemoved()) seat.gun.operator(-1);
        if (player.getForcedPose() == Pose.SWIMMING) player.setForcedPose(null);
        if (player.isAlive() && player.getPose() == Pose.SWIMMING) player.setPose(Pose.STANDING);
        if (!player.hasDisconnected())
            PacketDistributor.sendToPlayer(player, new ScopeState(seat.gun.getBlockPos(), false));
    }

    private static boolean valid(ServerPlayer player, Seat seat) {
        return seat.level == player.level() && player.isAlive() && !player.isSpectator()
                && !player.isPassenger() && !player.isSleeping() && player.distanceToSqr(seat.feet) < .09
                && seat.level.hasChunkAt(seat.gun.getBlockPos()) && !seat.gun.isRemoved()
                && seat.level.getBlockEntity(seat.gun.getBlockPos()) == seat.gun;
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var seat = ACTIVE.get(player.getUUID());
        if (seat == null) return;
        if (!valid(player, seat)) { close(player); return; }
        player.setYRot(seat.gun.yaw(player.getYRot()));
        player.setXRot(MG15Entity.pitch(player.getXRot()));
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) close(player);
    }

    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) close(player);
    }

    public static void fire(ServerPlayer player, BlockPos pos, boolean scoped, boolean leave) {
        var seat = ACTIVE.get(player.getUUID());
        if (seat == null || !seat.gun.getBlockPos().equals(pos)) return;
        if (leave || !valid(player, seat)) { close(player); return; }
        var gun = seat.gun;
        var feedPos = gun.feedPosition();
        if (!seat.level.hasChunkAt(feedPos) || !gun.shotReady(seat.level.getGameTime())
                || !(seat.level.getBlockEntity(feedPos) instanceof AmmoSupplyEntity feed)) return;
        float yaw = gun.yaw(player.getYRot()), pitch = MG15Entity.pitch(player.getXRot());
        float spread = scoped ? .065F : .56F;
        var rng = player.getRandom();
        Vec3 axis = Vec3.directionFromRotation(pitch, yaw);
        Vec3 ray = Vec3.directionFromRotation(pitch + (rng.nextFloat() * 2 - 1) * spread,
                yaw + (rng.nextFloat() * 2 - 1) * spread);
        MG15FireControl.manual(seat.level, player, gun, feed, axis, ray);
    }
}
