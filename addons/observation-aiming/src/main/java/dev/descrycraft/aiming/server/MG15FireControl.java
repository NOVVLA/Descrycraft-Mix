package dev.descrycraft.aiming.server;

import dev.descrycraft.aiming.ObservationAiming;
import dev.descrycraft.aiming.block.AmmoSupplyEntity;
import dev.descrycraft.aiming.block.MG15Entity;
import dev.descrycraft.descrycraft.firecontrol.FireControlEndpoint;
import dev.descrycraft.descrycraft.firecontrol.FireControlProvider;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class MG15FireControl implements FireControlProvider {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(ObservationAiming.ID, "mg15_trench");
    public static final MG15FireControl INSTANCE = new MG15FireControl();
    public static final int RANGE = 128, MAGAZINE = 100;
    private MG15FireControl() {}
    @Override public Identifier id() { return ID; }

    @Override public List<FireControlEndpoint> discover(ServerPlayer operator, List<BlockPos> cameras) {
        ServerLevel level = operator.level();
        var found = new ArrayList<FireControlEndpoint>();
        var visited = new java.util.HashSet<Long>();
        for (var camera : cameras) {
            int cx = camera.getX() >> 4, cz = camera.getZ() >> 4, spread = (RANGE + 15) >> 4;
            for (int x = cx - spread; x <= cx + spread; x++) for (int z = cz - spread; z <= cz + spread; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var entity : chunk.getBlockEntities().values()) {
                    if (!(entity instanceof MG15Entity gun)) continue;
                    if (Vec3.atCenterOf(camera).distanceToSqr(Vec3.atCenterOf(gun.getBlockPos())) > RANGE * RANGE) continue;
                    if (!visited.add(gun.getBlockPos().asLong())) continue;
                    var feedPos = gun.feedPosition();
                    if (!level.hasChunkAt(feedPos)) continue;
                    if (level.getBlockEntity(feedPos) instanceof AmmoSupplyEntity feed && feed.rounds() > 0)
                        found.add(new FireControlEndpoint(ID, gun.getBlockPos(), feed.rounds(),
                                ((dev.descrycraft.aiming.block.AmmoSupplyBlock) level.getBlockState(feedPos).getBlock()).capacity()));
                }
            }
        }
        return found;
    }

    public static Vec3 muzzle(MG15Entity gun) {
        return Vec3.atCenterOf(gun.getBlockPos()).add(0, .15, 0)
                .add(gun.facing().getUnitVec3().scale(1.5));
    }

    @Override public boolean fire(ServerLevel level, ServerPlayer operator, FireControlEndpoint endpoint, Vec3 target) {
        if (!(level.getBlockEntity(endpoint.pos()) instanceof MG15Entity gun)
                || !gun.getBlockState().is(ObservationAiming.MG15.get()) || !gun.shotReady(level.getGameTime()))
            return false;
        var feedPos = gun.feedPosition();
        if (!level.hasChunkAt(feedPos) || !(level.getBlockEntity(feedPos) instanceof AmmoSupplyEntity feed)
                || feed.rounds() <= 0) return false;
        return fire(level, operator, gun, feed, target);
    }

    public static boolean fire(ServerLevel level, ServerPlayer operator, MG15Entity gun,
                               AmmoSupplyEntity feed, Vec3 target) {
        Vec3 from = muzzle(gun);
        double distance = from.distanceTo(target);
        if (!Double.isFinite(distance) || distance < .1 || distance > RANGE
                || !level.hasChunksAt(BlockPos.min(BlockPos.containing(from), BlockPos.containing(target)),
                                      BlockPos.max(BlockPos.containing(from), BlockPos.containing(target)))
                || !gun.shotReady(level.getGameTime())) return false;
        var block = level.clip(new ClipContext(from, target, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (block.getType() != HitResult.Type.MISS
                && block.getLocation().distanceToSqr(from) + .16 < target.distanceToSqr(from)) return false;
        var entity = ProjectileUtil.getEntityHitResult(level, operator, from, target,
                new AABB(from, target).inflate(.25),
                e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator()
                        && e != operator && e.isPickable(), 0F);
        if (!feed.consume()) return false;
        gun.fired(level.getGameTime());
        level.sendParticles(ParticleTypes.CRIT, from.x, from.y, from.z, 1, .018, .018, .018, .02);
        level.playSound(null, gun.getBlockPos(), SoundEvents.CROSSBOW_SHOOT, SoundSource.BLOCKS, .72F, 1.15F);
        if (entity != null && entity.getEntity() instanceof LivingEntity living
                && (!(living instanceof net.minecraft.world.entity.player.Player victim) || operator.canHarmPlayer(victim))) {
            living.hurtServer(level, level.damageSources().playerAttack(operator), 6.5F);
        }
        return true;
    }
}
