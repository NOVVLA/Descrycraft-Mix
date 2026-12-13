package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.block.FlashBlock;
import dev.descrycraft.descrycraft.block.LivensRack;
import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.network.RackStatus;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class PatrolEvents {
    private static final Map<ServerLevel, PatrolEvents> WORLDS = new WeakHashMap<>();
    private final List<Trace> traces = new ArrayList<>();
    private final Map<UUID, BlockPos> listeners = new HashMap<>();
    private final Map<UUID, Boolean> scopes = new HashMap<>();
    private static PatrolEvents world(ServerLevel level) {
        return WORLDS.computeIfAbsent(level, k -> new PatrolEvents());
    }

    public static void fire(ServerPlayer player, boolean scoped) {
        world(player.level()).traces.add(start(player, scoped));
    }

    static Trace start(ServerPlayer player, boolean scoped) {
        var direction = player.getViewVector(1);
        if (!scoped) {
            var random = player.getRandom();
            double angle = random.nextDouble() * 2 * Math.PI;
            double spread = Math.sqrt(random.nextDouble()) * PatrolItem.hipSpread(player);
            var side = Vec3.directionFromRotation(0, player.getViewYRot(1) + 90);
            direction = direction.add(side.scale(Math.cos(angle) * spread))
                    .add(direction.cross(side).scale(Math.sin(angle) * spread)).normalize();
        }
        var v = direction.scale(4.5).add(player.getDeltaMovement().scale(0.35));
        var racks = scoped ? LivensRack.unlocked(player) : List.<LivensRack>of();
        var start = player.getEyePosition();
        return new Trace(player.getUUID(), start, start, v, racks.isEmpty() ? null : racks.getFirst());
    }

    static float damage(double distance) {
        // BF1 M1916 (post-update): 40 -> 35 between 40 and 80 game units.
        return (float) (50 * (1 - 0.125 * Math.clamp((distance - 40) / 40, 0, 1)));
    }

    record Trace(UUID owner, Vec3 start, Vec3 origin, Vec3 speed, LivensRack anchor) {
        // Sample the parabola from the initial velocity, without accumulating integration error.
        Vec3 nextPoint() {
            Vec3 flat = origin.add(speed);
            double dx = flat.x - start.x, dz = flat.z - start.z;
            double previous = origin.subtract(start).horizontalDistanceSqr();
            return flat.add(0, -.00035 * (dx * dx + dz * dz - previous), 0);
        }

        Trace step(ServerPlayer player) {
            if (!player.isAlive() || !owner.equals(player.getUUID())) return null;
            var level = player.level();
            Vec3 end = nextPoint();
            if (!level.hasChunksAt(BlockPos.containing(origin), BlockPos.containing(end))
                    || !level.isInWorldBounds(BlockPos.containing(end))) return null;
            var block = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            Vec3 stop = block.getLocation();
            LivingEntity target = null;
            for (var mob : level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, stop).inflate(0.2),
                    m -> m != player && m.isAlive() && !m.isSpectator() && m.isPickable())) {
                var cross = mob.getBoundingBox().inflate(0.04).clip(origin, stop);
                if (cross.isPresent()) { stop = cross.get(); target = mob; }
            }
            // Count zero transmits the exact displacement, without Gaussian scatter.
            Vec3 delta = stop.subtract(origin);
            double skip = origin.equals(start) ? 2.5 : 0;
            if (delta.length() > skip) {
                Vec3 from = origin.add(delta.normalize().scale(skip));
                Vec3 travel = stop.subtract(from);
                level.sendParticles(Descrycraft.TRACER.get(), from.x, from.y, from.z,
                        0, travel.x, travel.y, travel.z, 1);
            }
            if (target == null && block.getType() == HitResult.Type.MISS)
                return new Trace(owner, start, end, speed, anchor);
            if (target != null && (!(target instanceof Player other) || player.canHarmPlayer(other))) {
                double armor = target.getAttributeValue(Attributes.ARMOR);
                target.hurtServer(level, level.damageSources().thrown(player, player),
                        (float) (damage(start.distanceTo(stop)) * Math.max(0.2, 1 - armor * 0.035)));
            }
            if (anchor != null && !anchor.isRemoved() && LivensRack.unlocked(player).contains(anchor)) {
                BlockPos pos = target == null ? block.getBlockPos().relative(block.getDirection()) : BlockPos.containing(stop);
                FlashBlock.light(level, pos, 100);
                LivensRack.launch(player, stop);
            }
            return null;
        }
    }

    public static void noise(ServerLevel level, BlockPos pos) {
        var state = world(level);
        for (var mob : level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(60),
                m -> m instanceof Enemy && !m.isNoAi() && pos.distToCenterSqr(m.position()) <= 3600)) {
            state.listeners.put(mob.getUUID(), pos.immutable());
        }
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel server) WORLDS.remove(server);
    }

    @SubscribeEvent public static void tickPlayer(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) PatrolItem.tickReload(player);
    }

    @SubscribeEvent public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var state = world(level);
        for (int i = state.traces.size() - 1; i >= 0; i--) {
            Trace current = state.traces.get(i);
            Trace next = level.getPlayerByUUID(current.owner()) instanceof ServerPlayer player ? current.step(player) : null;
            if (next == null) state.traces.remove(i);
            else state.traces.set(i, next);
        }
        state.scopes.keySet().removeIf(id -> !PatrolItem.aiming(level.getPlayerByUUID(id)));
        for (var player : level.players()) {
            if (!PatrolItem.aiming(player)) continue;
            boolean ready = !LivensRack.unlocked(player).isEmpty();
            if (!Objects.equals(state.scopes.put(player.getUUID(), ready), ready))
                PacketDistributor.sendToPlayer(player, new RackStatus(ready));
        }
        if (level.getGameTime() % 20 != 0) return;
        state.listeners.entrySet().removeIf(entry -> {
            var pos = entry.getValue();
            if (!(level.getEntity(entry.getKey()) instanceof Mob mob) || !mob.isAlive()
                    || pos.distToCenterSqr(mob.position()) < 3 || mob.getTargetUnchecked() != null
                    || !level.hasChunkAt(pos)) return true;
            if (SmokeClouds.inside(mob)) return false;
            var path = mob.getNavigation().createPath(pos, 1);
            if (path == null) return true;
            mob.getNavigation().moveTo(path, 1.1);
            return false;
        });
    }
}
