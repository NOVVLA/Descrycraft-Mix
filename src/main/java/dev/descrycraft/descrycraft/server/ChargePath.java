package dev.descrycraft.descrycraft.server;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.List;
import java.util.Set;
import java.util.ArrayList;

/** Same swept player volume and ground probes for the gauge and the server's actual run. */
public final class ChargePath {
    public static final int TICKS = 40;
    public static final double STEP = .78;
    public static final double RANGE = STEP * TICKS;
    public static final float TURN_PER_TICK = 270F / TICKS;
    public static final TagKey<net.minecraft.world.level.block.Block> BREAKABLE =
            TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("descrycraft", "charge_breakable"));
    private static final double EPS = 1e-6;

    private ChargePath() {}

    public static Vec3 forward(Player player) {
        return Vec3.directionFromRotation(0, player.getYRot()).normalize();
    }

    // Fixed point of the 26.3 ground movement recurrence. getSpeed already includes sprint/effects.
    static double sprintSpeed(Player player) {
        var level = player.level();
        var below = player.getBlockPosBelowThatAffectsMyMovement();
        var ground = level.getBlockState(below);
        double friction = Mth.clamp(1 - (1 - ground.getFriction(level, below, player))
                * player.getAttributeValue(Attributes.FRICTION_MODIFIER), 0, 1);
        double drag = Mth.clamp(1 - .09 * player.getAttributeValue(Attributes.AIR_DRAG_MODIFIER), 0, 1);
        double factor = level.getBlockState(player.blockPosition()).getBlock().getSpeedFactor();
        if (factor == 1) factor = ground.getBlock().getSpeedFactor();
        double accel = .98 * player.getSpeed() * (friction > .6 ? .216 / Math.pow(friction, 3) : 1);
        return accel / Math.max(1e-6, 1 - friction * drag * factor);
    }

    public static boolean fullSprint(Player player, Vec3 movement) {
        if (!player.isSprinting() || !player.onGround() || player.horizontalCollision || player.isCrouching()
                || player.isUsingItem() || player.isPassenger() || player.isInLiquid() || player.onClimbable()
                || player.getAbilities().flying || player.isFallFlying() || player.isSwimming()) return false;
        double speed = sprintSpeed(player);
        // Exponential acceleration only approaches the mathematical limit; allow 0.5% for convergence.
        return speed > EPS && movement.dot(forward(player)) >= speed * .70
                && movement.horizontalDistance() >= speed * .995
                && movement.horizontalDistance() <= speed * 1.035 && Math.abs(movement.y) < EPS;
    }

    static boolean validTarget(Player player, LivingEntity mob) {
        return player != mob && mob.isAlive() && !mob.isSpectator() && mob.isPickable()
                && (!(mob instanceof Player other) || !other.getAbilities().invulnerable && player.canHarmPlayer(other));
    }

    public static LivingEntity sight(Player player) {
        var level = player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 direction = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
        Vec3 end = eye;
        for (int i = 4; i <= 64; i += 4) {
            Vec3 next = eye.add(direction.scale(i));
            var area = new AABB(end, next);
            if (!level.hasChunksAt(BlockPos.containing(area.getMinPosition()), BlockPos.containing(area.getMaxPosition()))) break;
            end = next;
        }
        LivingEntity seen = null;
        double best = Double.POSITIVE_INFINITY;
        double range = end.distanceTo(eye);
        for (var mob : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1.1),
                m -> m != player && m.isAlive() && !m.isSpectator() && !m.isInvisibleTo(player) && m.isPickable())) {
            var box = mob.getBoundingBox();
            double depth = box.getCenter().subtract(eye).dot(direction);
            if (depth <= 0 || depth > range) continue;
            var exact = box.clip(eye, end);
            Vec3 aim = eye.add(direction.scale(depth));
            Vec3 sample = exact.orElseGet(() -> new Vec3(Math.clamp(aim.x, box.minX, box.maxX),
                    Math.clamp(aim.y, box.minY, box.maxY), Math.clamp(aim.z, box.minZ, box.maxZ)));
            double offset = exact.isPresent() ? 0 : sample.distanceTo(aim);
            double tolerance = Math.min(1, .18 + depth * .025);
            double score = exact.isPresent() ? sample.distanceTo(eye) : 100 + offset / tolerance;
            if (offset > tolerance || score >= best) continue;
            // Test the actual surface, not the expanded aim region in front of a wall.
            if (level.clip(new ClipContext(eye, sample, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            best = score;
            seen = mob;
        }
        return seen;
    }

    public static boolean fragile(Player p, BlockPos pos) {
        var state = p.level().getBlockState(pos);
        return state.is(BREAKABLE) && !state.hasBlockEntity() && state.getDestroySpeed(p.level(), pos) >= 0;
    }

    private static List<BlockPos> brush(Player p, AABB box, Vec3 delta) {
        var sweep = box.expandTowards(delta).deflate(EPS);
        var result = new ArrayList<BlockPos>();
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(sweep.getMinPosition()), BlockPos.containing(sweep.getMaxPosition()))) {
            if (pos.getY() + 1 > box.minY + EPS && fragile(p, pos)) result.add(pos.immutable());
        }
        return result;
    }

    private static Vec3 clip(Player p, AABB box, Vec3 delta, boolean brush) {
        var level = p.level();
        if (brush) {
            var context = new EntityCollisionContext(p, false, false) {
                @Override public VoxelShape getCollisionShape(BlockState state, CollisionGetter getter, BlockPos pos) {
                    return pos.getY() + 1 > box.minY + EPS && fragile(p, pos) ? Shapes.empty()
                            : super.getCollisionShape(state, getter, pos);
                }
            };
            return Entity.collideBoundingBox(context, delta, box, level,
                    level.getEntityCollisions(p, box.expandTowards(delta)));
        }
        return Entity.collideBoundingBox(p, delta, box, level,
                level.getEntityCollisions(p, box.expandTowards(delta)));
    }

    public static AABB step(Player p, AABB box, Vec3 delta, boolean jump) {
        return step(p, box, delta, jump, false);
    }

    private static AABB step(Player p, AABB box, Vec3 delta, boolean jump, boolean brush) {
        var level = p.level();
        var span = box.expandTowards(delta).inflate(0, 1.51, 0);
        if (!level.getWorldBorder().isWithinBounds(span)
                || !level.hasChunksAt(BlockPos.containing(span.getMinPosition()), BlockPos.containing(span.getMaxPosition()))) return null;
        double rise = 0;
        if (clip(p, box, delta, brush).distanceToSqr(delta) > EPS * EPS) {
            rise = clip(p, box, new Vec3(0, jump ? 1.5 : 1, 0), brush).y;
            if (rise < EPS || clip(p, box.move(0, rise, 0), delta, brush).distanceToSqr(delta) > EPS * EPS) return null;
        }
        var across = box.move(0, rise, 0).move(delta);
        double fall = clip(p, across, new Vec3(0, -rise - 1.01, 0), false).y;
        if (rise + fall < -1 - EPS) return null;
        var landing = across.move(0, fall, 0);
        return level.containsAnyLiquid(landing.deflate(.001)) ? null : landing;
    }

    public record Move(AABB box, List<BlockPos> blocks) {}

    public static Move plan(Player p, AABB box, Vec3 heading, double speed, boolean jump, Set<BlockPos> cleared) {
        var span = box.expandTowards(heading.scale(speed)).inflate(0, 1.51, 0);
        if (!p.level().getWorldBorder().isWithinBounds(span)
                || !p.level().hasChunksAt(BlockPos.containing(span.getMinPosition()),
                        BlockPos.containing(span.getMaxPosition()))) return null;
        var blocks = brush(p, box, heading.scale(speed));
        boolean slows = blocks.stream().anyMatch(pos -> !cleared.contains(pos));
        var delta = heading.scale(speed * (slows ? .9 : 1));
        var next = step(p, box, delta, jump, true);
        if (next == null) return null;
        return new Move(next, brush(p, box.minmax(next), Vec3.ZERO));
    }

    // A contact must be both inside the swept corridor and visible from within that corridor.
    static LivingEntity contact(Player p, AABB from, AABB to, Vec3 heading) {
        var start = from.getCenter();
        var end = to.getCenter().add(heading.scale(.86));
        var area = from.minmax(to).expandTowards(heading.scale(.86)).inflate(.02);
        LivingEntity first = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var mob : p.level().getEntitiesOfClass(LivingEntity.class, area, m -> validTarget(p, m))) {
            var b = mob.getBoundingBox();
            var corridor = b.inflate(p.getBbWidth() / 2, p.getBbHeight() / 2 - .03, p.getBbWidth() / 2);
            var hit = corridor.contains(start) ? start : corridor.clip(start, end).orElse(null);
            if (hit == null) continue;
            double d2 = hit.distanceToSqr(start);
            if (d2 >= nearest) continue;
            Vec3 edge = new Vec3(Math.clamp(hit.x, b.minX, b.maxX),
                    Math.clamp(hit.y, b.minY, b.maxY), Math.clamp(hit.z, b.minZ, b.maxZ));
            if (p.level().clip(new ClipContext(to.getCenter(), edge, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) continue;
            first = mob;
            nearest = d2;
        }
        return first;
    }

    public record Forecast(double distance, double target, boolean reachable, boolean jump, boolean blocked) {}

    public static Forecast forecast(Player p, Vec3 heading, int ticks, LivingEntity target) {
        AABB box = p.getBoundingBox();
        var cleared = new java.util.HashSet<BlockPos>();
        double travelled = 0;
        boolean jump = false, reachable = false, jumpedLastTick = false;
        double distance = -1;
        if (target != null) {
            var b = target.getBoundingBox();
            var pos = p.position();
            distance = Math.hypot(Math.clamp(pos.x, b.minX, b.maxX) - pos.x,
                    Math.clamp(pos.z, b.minZ, b.maxZ) - pos.z);
        }
        LivingEntity first = null;
        int i = 0;
        for (; i < ticks; i++) {
            var move = plan(p, box, heading, STEP, false, cleared);
            var next = move == null ? null : move.box();
            boolean needsJump = next == null;
            if (needsJump && !jumpedLastTick) {
                move = plan(p, box, heading, STEP, true, cleared);
                next = move == null ? null : move.box();
                if (first == null && next != null) jump = true;
            }
            if (next == null) break;
            jumpedLastTick = needsJump;
            cleared.addAll(move.blocks());
            travelled += Math.hypot(next.getCenter().x - box.getCenter().x, next.getCenter().z - box.getCenter().z);
            if (target != null && first == null) {
                first = contact(p, box, next, heading);
                reachable = first == target;
            }
            box = next;
        }
        return new Forecast(travelled, distance, reachable, jump,
                !reachable && (i < ticks || first != null));
    }
}
