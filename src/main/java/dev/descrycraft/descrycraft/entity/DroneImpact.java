package dev.descrycraft.descrycraft.entity;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.registry.DroneEffects;
import dev.descrycraft.descrycraft.server.SmokeClouds;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class DroneImpact extends ExplosionDamageCalculator {
    // Server explosion events are synchronous. Key by source to keep chained events separate.
    private static final Map<DamageSource, DroneImpact> ACTIVE = new IdentityHashMap<>();
    private final boolean heavy;
    private final @Nullable BlockPos contact;
    private static final int FRAGMENT_RADIUS = 25, SUPPRESSION_RADIUS = 18, SHOCK_RADIUS = 9;
    // 26.3 ZombieHorse.createAttributes() gives 25 HP, not the old 15 HP.
    private static final float AIR_DAMAGE = 1.5F * 25;
    private record Hit(LivingEntity target, boolean exposed, boolean outerDamage) {}
    private final List<Hit> hits = new ArrayList<>();

    private DroneImpact(boolean heavy, @Nullable BlockPos contact) {
        this.heavy = heavy;
        this.contact = contact;
    }

    public static void apply(ServerLevel level, ReconDroneEntity drone, Vec3 at, @Nullable BlockPos contact) {
        if (!drone.isAttackDrone()) return;
        if (drone.hasModule(DroneModules.SMOKE)) {
            SmokeClouds.release(level, BlockPos.containing(at));
            return;
        }
        var rules = new DroneImpact(drone.hasModule(DroneModules.HIGH_EXPLOSIVE), contact);
        DamageSource source = level.damageSources().explosion(drone, drone.getPilot());
        ACTIVE.put(source, rules);
        try {
            // Vanilla checks entities out to twice its explosion power.
            level.explode(drone, source, rules, at.x, at.y, at.z, rules.heavy ? 1.5F : 3F,
                    false, Level.ExplosionInteraction.MOB);
        } finally {
            ACTIVE.remove(source);
        }
        for (Hit hit : rules.hits) {
            LivingEntity target = hit.target();
            if (!target.isAlive() || target.level() != level) continue;
            if (rules.heavy) {
                if (hit.exposed()) DroneEffects.shock(target);
                continue;
            }
            if (hit.outerDamage() && drone.doTeamsAllowDamage(target)) {
                target.hurtServer(level, source, AIR_DAMAGE);
                if (!target.isAlive()) continue;
            }
            target.addEffect(new MobEffectInstance(DroneEffects.FRAGMENT, 60));
            if (hit.exposed()) {
                target.addEffect(new MobEffectInstance(DroneEffects.SUPPRESSED, 60));
                if (target instanceof Player) {
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60));
                    target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 60));
                }
            }
        }
    }

    // Capture cover before vanilla removes blocks, but apply effects only to survivors.
    private void collectHits(ServerLevel level, Explosion explosion) {
        Vec3 at = explosion.center();
        int radius = heavy ? SHOCK_RADIUS : FRAGMENT_RADIUS;
        int visibleRadius = heavy ? SHOCK_RADIUS : SUPPRESSION_RADIUS;
        for (var target : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius + 0.01))) {
            double d2 = target.distanceToSqr(at);
            if (d2 > radius * radius || !target.isAlive() || target.isSpectator()) continue;
            boolean exposed = d2 <= visibleRadius * visibleRadius && level.clip(new ClipContext(at,
                    target.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target))
                    .getType() == HitResult.Type.MISS;
            // Keep the vanilla 3-power explosion intact (blocks and knockback). Only extend HP loss.
            boolean outer = !heavy && d2 > 36 && d2 <= 100 && !target.ignoreExplosion(explosion);
            hits.add(new Hit(target, exposed, outer));
        }
    }

    private static void debris(ServerLevel level, Vec3 at) {
        // Fixed budget, sampling loaded columns only. The surface can be above the blast on slopes.
        var random = level.getRandom();
        for (int i = 0; i < 96; i++) {
            double r = FRAGMENT_RADIUS * Math.sqrt((i + random.nextDouble()) / 96);
            double angle = random.nextDouble() * Math.TAU;
            double x = at.x + Math.cos(angle) * r, z = at.z + Math.sin(angle) * r;
            if (!level.hasChunkAt(BlockPos.containing(x, at.y, z))) continue;
            double dy = Math.sqrt(FRAGMENT_RADIUS * FRAGMENT_RADIUS - r * r);
            Vec3 start = new Vec3(x, at.y + Math.min(3, dy), z);
            var hit = level.clip(new ClipContext(start, new Vec3(x, at.y - dy, z),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.MISS || hit.isInside()) continue;
            var state = level.getBlockState(hit.getBlockPos());
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state, hit.getBlockPos()),
                    x, hit.getLocation().y + 0.18, z, 5, 0.2, 0.12, 0.2, 0.16);
        }
    }

    @Override
    public float getEntityDamageAmount(Explosion explosion, Entity entity, float exposure) {
        double distance = entity.distanceToSqr(explosion.center());
        if (heavy) return distance <= 9 ? 180 : 0;
        return distance <= 100 ? AIR_DAMAGE + (distance <= 1 ? 15 : 0) : 0;
    }

    @Override
    public boolean shouldBlockExplode(Explosion explosion, BlockGetter reader, BlockPos pos,
                                      BlockState state, float power) {
        return !heavy && pos.distToCenterSqr(explosion.center()) <= 1
                && state.getDestroySpeed(reader, pos) >= 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void prepare(ExplosionEvent.Detonate event) {
        var explosion = event.getExplosion();
        DroneImpact rules = ACTIVE.get(explosion.getDamageSource());
        if (rules == null) return;
        ServerLevel level = explosion.level();
        rules.collectHits(level, explosion);
        if (!rules.heavy) {
            debris(level, explosion.center());
            return;
        }
        if (explosion.getBlockInteraction() == Explosion.BlockInteraction.KEEP) return;
        // Build the exact sphere before protection mods filter the event. Vanilla handles drops.
        List<BlockPos> blocks = event.getAffectedBlocks();
        Vec3 center = explosion.center();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(center.subtract(3, 3, 3)),
                BlockPos.containing(center.add(3, 3, 3)))) {
            if (pos.distToCenterSqr(center) > 9 || !level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || (state.is(Blocks.BEDROCK) && !pos.equals(rules.contact))) continue;
            blocks.add(pos.immutable());
        }
    }

    /** Resolve the collision face even when the drone's centre remains in the adjacent air cell. */
    static @Nullable BlockPos contact(ServerLevel level, AABB box, Vec3 blocked) {
        AABB edge = box.move(blocked.normalize().scale(0.001));
        BlockPos closest = null;
        double best = Double.POSITIVE_INFINITY;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(edge.minX, edge.minY, edge.minZ),
                BlockPos.containing(edge.maxX, edge.maxY, edge.maxZ))) {
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            double distance = pos.distToCenterSqr(edge.getCenter());
            if (distance < best && shape.toAabbs().stream().anyMatch(part -> part.move(pos).intersects(edge))) {
                closest = pos.immutable();
                best = distance;
            }
        }
        return closest;
    }
}
